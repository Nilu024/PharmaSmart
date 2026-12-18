package com.pharmasmart.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

import com.pharmasmart.dto.ReportData;
import com.pharmasmart.entity.RestrictedDrugRegister;
import com.pharmasmart.repository.RestrictedDrugRegisterRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Builds report tables with aggregate SQL; exporters turn them into HTML, Excel or PDF. */
@Service
public class ReportService {
    public static final List<String> TYPES = List.of("sales", "purchases", "profit", "inventory", "expiry-loss", "dead-stock", "low-stock");
    private static final DateTimeFormatter DT = DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm");

    private final JdbcTemplate jdbc;
    private final RestrictedDrugRegisterRepository register;
    private final SystemSettingsService settings;
    private final Clock clock;

    public ReportService(JdbcTemplate jdbc, RestrictedDrugRegisterRepository register, SystemSettingsService settings, Clock businessClock) {
        this.jdbc = jdbc; this.register = register; this.settings = settings; this.clock = businessClock;
    }

    @Transactional(readOnly = true)
    public ReportData build(String type, LocalDate from, LocalDate to) {
        LocalDateTime f = from.atStartOfDay(), t = to.plusDays(1).atStartOfDay();
        String period = "From " + from + " to " + to;
        return switch (type) {
            case "sales" -> sales(f, t, period);
            case "purchases" -> purchases(from, to, period);
            case "profit" -> profit(f, t, period);
            case "inventory" -> inventory();
            case "expiry-loss" -> expiryLoss(f, t, period);
            case "dead-stock" -> deadStock();
            case "low-stock" -> lowStock();
            default -> throw new IllegalArgumentException("Unknown report " + type);
        };
    }

    private ReportData sales(LocalDateTime f, LocalDateTime t, String period) {
        List<List<String>> rows = jdbc.query("""
                SELECT s.invoice_number, s.sale_date, COALESCE(c.customer_name, 'Walk-in'), s.subtotal, s.tax_amount, s.discount_amount, s.grand_total, s.sale_status
                  FROM sales s LEFT JOIN customers c ON c.id = s.customer_id WHERE s.sale_date >= ? AND s.sale_date < ? ORDER BY s.sale_date
                """, (rs, i) -> List.of(rs.getString(1), rs.getTimestamp(2).toLocalDateTime().format(DT), rs.getString(3), rs.getBigDecimal(4).toPlainString(),
                rs.getBigDecimal(5).toPlainString(), rs.getBigDecimal(6).toPlainString(), rs.getBigDecimal(7).toPlainString(), rs.getString(8)), f, t);
        BigDecimal total = money("SELECT COALESCE(SUM(grand_total),0) FROM sales WHERE sale_status='COMPLETED' AND sale_date >= ? AND sale_date < ?", f, t);
        return new ReportData("Sales report", period, List.of("Invoice", "Date", "Customer", "Taxable value", "GST", "Discount", "Total", "Status"), rows, List.of("Completed sales total: " + total.toPlainString()));
    }

    private ReportData purchases(LocalDate from, LocalDate to, String period) {
        List<List<String>> rows = jdbc.query("""
                SELECT g.receipt_number, g.received_date, COALESCE(s.supplier_name, '-'), COALESCE(g.supplier_invoice_number, '-'), g.total_received_value
                  FROM goods_receipts g LEFT JOIN purchase_orders po ON po.id = g.purchase_order_id LEFT JOIN suppliers s ON s.id = po.supplier_id
                 WHERE g.received_date >= ? AND g.received_date <= ? ORDER BY g.received_date
                """, (rs, i) -> List.of(rs.getString(1), rs.getDate(2).toString(), rs.getString(3), rs.getString(4), rs.getBigDecimal(5).toPlainString()), from, to);
        BigDecimal total = money("SELECT COALESCE(SUM(total_received_value),0) FROM goods_receipts WHERE received_date >= ? AND received_date <= ?", from, to);
        return new ReportData("Purchase report", period, List.of("Receipt", "Date", "Supplier", "Supplier invoice", "Value received"), rows, List.of("Total received: " + total.toPlainString()));
    }

    /** Profit per medicine: taxable revenue minus the purchase cost of the batches sold (returns are not netted). */
    private ReportData profit(LocalDateTime f, LocalDateTime t, String period) {
        List<List<String>> rows = jdbc.query("""
                SELECT m.medicine_name, SUM(si.base_quantity),
                       SUM(si.total_amount - si.cgst_amount - si.sgst_amount - si.igst_amount) AS revenue,
                       SUM(si.base_quantity * b.purchase_price) AS cost
                  FROM sale_items si JOIN sales s ON s.id = si.sale_id AND s.sale_status = 'COMPLETED'
                  JOIN medicines m ON m.id = si.medicine_id JOIN medicine_batches b ON b.id = si.batch_id
                 WHERE s.sale_date >= ? AND s.sale_date < ? GROUP BY m.id, m.medicine_name ORDER BY revenue DESC
                """, (rs, i) -> {
            BigDecimal rev = rs.getBigDecimal(3), cost = rs.getBigDecimal(4).setScale(2, java.math.RoundingMode.HALF_UP);
            BigDecimal profit = rev.subtract(cost);
            String margin = rev.signum() == 0 ? "0" : profit.multiply(BigDecimal.valueOf(100)).divide(rev, 1, java.math.RoundingMode.HALF_UP).toPlainString();
            return List.of(rs.getString(1), rs.getBigDecimal(2).stripTrailingZeros().toPlainString(), rev.toPlainString(), cost.toPlainString(), profit.toPlainString(), margin);
        }, f, t);
        BigDecimal total = BigDecimal.ZERO;
        for (List<String> r : rows) { total = total.add(new BigDecimal(r.get(4))); }
        return new ReportData("Profit report", period, List.of("Medicine", "Units sold (base)", "Revenue (ex-GST)", "Cost", "Profit", "Margin %"), rows, List.of("Total profit: " + total.toPlainString(), "Cost is the purchase price of the batches sold. Customer returns are not netted."));
    }

    private ReportData inventory() {
        List<List<String>> rows = jdbc.query("""
                SELECT m.medicine_name, b.batch_number, b.expiry_date, b.status, b.available_quantity, b.purchase_price, b.available_quantity * b.purchase_price
                  FROM medicine_batches b JOIN medicines m ON m.id = b.medicine_id WHERE b.available_quantity > 0 ORDER BY m.medicine_name, b.expiry_date
                """, (rs, i) -> List.of(rs.getString(1), rs.getString(2), rs.getDate(3).toString(), rs.getString(4), rs.getBigDecimal(5).stripTrailingZeros().toPlainString(),
                rs.getBigDecimal(6).stripTrailingZeros().toPlainString(), rs.getBigDecimal(7).setScale(2, java.math.RoundingMode.HALF_UP).toPlainString()));
        BigDecimal total = BigDecimal.ZERO;
        for (List<String> r : rows) { total = total.add(new BigDecimal(r.get(6))); }
        return new ReportData("Inventory report", "As of " + LocalDate.now(clock), List.of("Medicine", "Batch", "Expiry", "Status", "Quantity (base)", "Cost / base unit", "Value at cost"), rows, List.of("Total stock value at cost: " + total.toPlainString()));
    }

    private ReportData expiryLoss(LocalDateTime f, LocalDateTime t, String period) {
        List<List<String>> rows = jdbc.query("""
                SELECT m.medicine_name, b.batch_number, b.expiry_date, a.action_type, a.value_at_risk, a.decision_date
                  FROM expiry_actions a JOIN medicine_batches b ON b.id = a.batch_id JOIN medicines m ON m.id = b.medicine_id
                 WHERE a.status = 'COMPLETED' AND a.decision_date >= ? AND a.decision_date < ? ORDER BY a.decision_date
                """, (rs, i) -> List.of(rs.getString(1), rs.getString(2), rs.getDate(3).toString(), String.valueOf(rs.getString(4)), rs.getBigDecimal(5).toPlainString(), rs.getTimestamp(6).toLocalDateTime().format(DT)), f, t);
        BigDecimal lost = money("SELECT COALESCE(SUM(value_at_risk),0) FROM expiry_actions WHERE status='COMPLETED' AND action_type='WRITE_OFF' AND decision_date >= ? AND decision_date < ?", f, t);
        BigDecimal recovered = money("SELECT COALESCE(SUM(value_at_risk),0) FROM expiry_actions WHERE status='COMPLETED' AND action_type IN ('SUPPLIER_RETURN','TRANSFER') AND decision_date >= ? AND decision_date < ?", f, t);
        return new ReportData("Expiry-loss report", period, List.of("Medicine", "Batch", "Expiry", "Action", "Value (at cost)", "Decided"), rows,
                List.of("Written off (loss): " + lost.toPlainString(), "Returned or transferred (recovered or moved): " + recovered.toPlainString()));
    }

    private ReportData deadStock() {
        int days = Integer.parseInt(settings.get("dead_stock.days", "90"));
        LocalDateTime cutoff = LocalDate.now(clock).minusDays(days).atStartOfDay();
        List<List<String>> rows = jdbc.query("""
                SELECT m.medicine_name, st.qty, st.val, ls.last_sale
                  FROM medicines m
                  JOIN (SELECT medicine_id, SUM(available_quantity) qty, SUM(available_quantity * purchase_price) val FROM medicine_batches WHERE available_quantity > 0 GROUP BY medicine_id) st ON st.medicine_id = m.id
                  LEFT JOIN (SELECT si.medicine_id, MAX(s.sale_date) last_sale FROM sale_items si JOIN sales s ON s.id = si.sale_id WHERE s.sale_status = 'COMPLETED' GROUP BY si.medicine_id) ls ON ls.medicine_id = m.id
                 WHERE ls.last_sale IS NULL OR ls.last_sale < ? ORDER BY st.val DESC
                """, (rs, i) -> List.of(rs.getString(1), rs.getBigDecimal(2).stripTrailingZeros().toPlainString(), rs.getBigDecimal(3).setScale(2, java.math.RoundingMode.HALF_UP).toPlainString(),
                rs.getTimestamp(4) == null ? "Never sold" : rs.getTimestamp(4).toLocalDateTime().toLocalDate().toString()), cutoff);
        BigDecimal total = BigDecimal.ZERO;
        for (List<String> r : rows) { total = total.add(new BigDecimal(r.get(2))); }
        return new ReportData("Dead-stock report", "No sale in the last " + days + " days", List.of("Medicine", "Quantity (base)", "Value at cost", "Last sale"), rows, List.of("Capital tied up: " + total.toPlainString()));
    }

    private ReportData lowStock() {
        LocalDate today = LocalDate.now(clock);
        List<List<String>> rows = jdbc.query("""
                SELECT m.medicine_name, COALESCE(SUM(b.available_quantity), 0), m.reorder_level
                  FROM medicines m LEFT JOIN medicine_batches b ON b.medicine_id = m.id AND b.status = 'ACTIVE' AND b.expiry_date >= ?
                 WHERE m.status = 'ACTIVE' AND m.reorder_level > 0 GROUP BY m.id, m.medicine_name, m.reorder_level
                HAVING COALESCE(SUM(b.available_quantity), 0) <= m.reorder_level ORDER BY m.medicine_name
                """, (rs, i) -> List.of(rs.getString(1), rs.getBigDecimal(2).stripTrailingZeros().toPlainString(), rs.getBigDecimal(3).stripTrailingZeros().toPlainString()), today);
        return new ReportData("Low-stock report", "As of " + today, List.of("Medicine", "Usable stock (base)", "Reorder level"), rows, List.of(rows.size() + " medicine(s) at or below reorder level"));
    }

    /** Inspection-ready register of restricted drug dispensing for a period. */
    @Transactional(readOnly = true)
    public ReportData restrictedRegister(LocalDate from, LocalDate to) {
        List<List<String>> rows = new ArrayList<>();
        for (RestrictedDrugRegister r : register.listBetween(from.atStartOfDay(), to.plusDays(1).atStartOfDay())) {
            rows.add(List.of(r.getDispensedAt().format(DT), r.getSale().getInvoiceNumber(), r.getMedicine().getMedicineName() + " [" + r.getMedicine().getPrescriptionCategory() + "]",
                    r.getBatch().getBatchNumber(), r.getBatch().getExpiryDate().toString(), r.getQuantityDispensed().stripTrailingZeros().toPlainString(),
                    r.getPatientName(), r.getPatientAddress() == null ? "" : r.getPatientAddress(), r.getPrescriberName(), r.getPrescriberRegistrationNo(), r.getDispensedBy().getFullName()));
        }
        return new ReportData("Restricted drug register (Schedule H, H1, X)", "From " + from + " to " + to + ". Verify the required fields against the current Drugs and Cosmetics Rules before relying on this export.",
                List.of("Dispensed at", "Invoice", "Medicine", "Batch", "Expiry", "Quantity (base units)", "Patient", "Patient address", "Prescriber", "Prescriber reg. no.", "Dispensing pharmacist"), rows, List.of(rows.size() + " entries"));
    }

    private BigDecimal money(String sql, Object... args) {
        BigDecimal v = jdbc.queryForObject(sql, BigDecimal.class, args);
        return v == null ? BigDecimal.ZERO : v;
    }
}
