package com.pharmasmart.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import com.pharmasmart.constants.SettingKeys;
import com.pharmasmart.entity.ReorderSuggestion;
import com.pharmasmart.repository.MedicineRepository;
import com.pharmasmart.repository.ReorderSuggestionRepository;
import com.pharmasmart.repository.SupplierRepository;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Low-stock alerts and reorder suggestions (run by scheduled jobs; also callable from tests). */
@Service
public class StockAlertService {
    private final JdbcTemplate jdbc;
    private final NotificationService notifications;
    private final SystemSettingsService settings;
    private final ReorderSuggestionRepository suggestions;
    private final MedicineRepository medicines;
    private final SupplierRepository suppliers;
    private final Clock clock;

    public StockAlertService(JdbcTemplate jdbc, NotificationService notifications, SystemSettingsService settings,
                             ReorderSuggestionRepository suggestions, MedicineRepository medicines, SupplierRepository suppliers, Clock businessClock) {
        this.jdbc = jdbc; this.notifications = notifications; this.settings = settings; this.suggestions = suggestions;
        this.medicines = medicines; this.suppliers = suppliers; this.clock = businessClock;
    }

    private record Low(long id, String name, BigDecimal stock, BigDecimal reorder) { }

    private List<Low> lowStock(LocalDate today) {
        return jdbc.query("""
                SELECT m.id, m.medicine_name, COALESCE(SUM(b.available_quantity), 0) AS stock, m.reorder_level
                  FROM medicines m
                  LEFT JOIN medicine_batches b ON b.medicine_id = m.id AND b.status = 'ACTIVE' AND b.expiry_date >= ?
                 WHERE m.status = 'ACTIVE' AND m.reorder_level > 0
                 GROUP BY m.id, m.medicine_name, m.reorder_level
                HAVING COALESCE(SUM(b.available_quantity), 0) <= m.reorder_level
                """, (rs, i) -> new Low(rs.getLong(1), rs.getString(2), rs.getBigDecimal(3), rs.getBigDecimal(4)), today);
    }

    @Transactional
    public int runLowStock() {
        int raised = 0;
        for (Low l : lowStock(LocalDate.now(clock))) {
            if (!notifications.raisedToday("LOW_STOCK", "MEDICINE", l.id())) {
                notifications.notifyAll("LOW_STOCK", "Low stock: " + l.name(),
                        l.name() + " has " + l.stock().stripTrailingZeros().toPlainString() + " in stock (reorder level " + l.reorder().stripTrailingZeros().toPlainString() + ").", "MEDICINE", l.id());
                raised++;
            }
        }
        return raised;
    }

    /** Suggested quantity = average daily sales x (lead time + cover days) - current stock. */
    @Transactional
    public int generateReorderSuggestions() {
        LocalDate today = LocalDate.now(clock);
        int lead = Integer.parseInt(settings.get("reorder.lead_time_days", "7"));
        int cover = Integer.parseInt(settings.get("reorder.cover_days", "14"));
        int created = 0;
        for (Low l : lowStock(today)) {
            BigDecimal sold = jdbc.queryForObject("""
                    SELECT COALESCE(SUM(si.base_quantity), 0) FROM sale_items si JOIN sales s ON s.id = si.sale_id
                     WHERE si.medicine_id = ? AND s.sale_status = 'COMPLETED' AND s.sale_date >= ?
                    """, BigDecimal.class, l.id(), today.minusDays(30).atStartOfDay());
            BigDecimal daily = sold.divide(BigDecimal.valueOf(30), 3, RoundingMode.HALF_UP);
            BigDecimal target = daily.multiply(BigDecimal.valueOf(lead + cover));
            BigDecimal qty = target.max(l.reorder().multiply(BigDecimal.valueOf(2))).subtract(l.stock()).max(BigDecimal.ZERO).setScale(3, RoundingMode.CEILING);
            if (qty.signum() == 0) { continue; }
            Long supplierId = null;
            try {
                supplierId = jdbc.queryForObject("""
                        SELECT po.supplier_id FROM goods_receipt_items gi JOIN goods_receipts g ON g.id = gi.goods_receipt_id
                          JOIN purchase_orders po ON po.id = g.purchase_order_id
                         WHERE gi.medicine_id = ? ORDER BY g.id DESC LIMIT 1""", Long.class, l.id());
            } catch (EmptyResultDataAccessException ignored) { /* never purchased: no suggested supplier */ }
            ReorderSuggestion s = suggestions.findFirstByMedicineIdAndStatus(l.id(), "PENDING").orElse(null);
            if (s == null) { s = new ReorderSuggestion(); s.setMedicine(medicines.getReferenceById(l.id())); s.setStatus("PENDING"); created++; }
            s.setCurrentStock(l.stock()); s.setAverageDailySales(daily); s.setSuggestedQuantity(qty); s.setLeadTimeDays(lead);
            s.setSuggestedSupplier(supplierId == null ? null : suppliers.getReferenceById(supplierId));
            suggestions.save(s);
        }
        return created;
    }

    @Transactional(readOnly = true)
    public Page<ReorderSuggestion> suggestions(int page) { return suggestions.recent(PageRequest.of(Math.max(page, 0), 15)); }

    @Transactional
    public void dismiss(Long id, Long userId) {
        suggestions.findById(id).ifPresent(s -> { s.setStatus("DISMISSED"); });
    }
}
