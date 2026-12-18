package com.pharmasmart.service;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.pharmasmart.constants.BatchStatus;
import com.pharmasmart.constants.Statuses;
import com.pharmasmart.dto.BatchForm;
import com.pharmasmart.entity.Medicine;
import com.pharmasmart.entity.MedicineBatch;
import com.pharmasmart.entity.StockMovement;
import com.pharmasmart.exception.BusinessRuleException;
import com.pharmasmart.exception.ResourceNotFoundException;
import com.pharmasmart.repository.MedicineBatchRepository;
import com.pharmasmart.repository.MedicineRepository;
import com.pharmasmart.repository.StockMovementRepository;
import com.pharmasmart.security.CurrentUser;
import com.pharmasmart.util.CsvParser;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class InventoryService {
    private final MedicineBatchRepository batches;
    private final MedicineRepository medicines;
    private final StockMovementRepository movements;
    private final UnitConversionService units;
    private final StockLedgerService ledger;
    private final AuditService audit;
    private final Clock clock;

    public InventoryService(MedicineBatchRepository batches, MedicineRepository medicines, StockMovementRepository movements,
                            UnitConversionService units, StockLedgerService ledger, AuditService audit, Clock businessClock) {
        this.batches = batches; this.medicines = medicines; this.movements = movements; this.units = units;
        this.ledger = ledger; this.audit = audit; this.clock = businessClock;
    }

    @Transactional(readOnly = true)
    public Page<MedicineBatch> search(String q, String status, int page) {
        Set<BatchStatus> statuses = status == null || status.isBlank() ? EnumSet.allOf(BatchStatus.class) : EnumSet.of(BatchStatus.valueOf(status));
        return batches.search(q == null ? "" : q.trim(), statuses, PageRequest.of(Math.max(page, 0), 15, Sort.by("expiryDate", "id")));
    }

    @Transactional(readOnly = true)
    public List<MedicineBatch> allInStock() { return batches.findAllInStock(); }

    @Transactional(readOnly = true)
    public MedicineBatch get(Long id) {
        MedicineBatch b = batches.findById(id).orElseThrow(() -> new ResourceNotFoundException("Batch " + id + " not found"));
        b.getMedicine().getMedicineName();
        return b;
    }

    @Transactional(readOnly = true)
    public Page<StockMovement> movements(Long batchId, int page) {
        return movements.findByBatchId(batchId, PageRequest.of(Math.max(page, 0), 20, Sort.by(Sort.Direction.DESC, "id")));
    }

    @Transactional(readOnly = true)
    public List<Medicine> activeMedicines() { return medicines.findByStatusOrderByMedicineName(Statuses.ACTIVE); }

    /** Registers a new batch with opening stock (stock that was on the shelf before PharmaSmart). */
    @Transactional
    public MedicineBatch registerOpeningBatch(BatchForm f) {
        return createBatch(f, Statuses.MV_OPENING, "Opening stock");
    }

    private MedicineBatch createBatch(BatchForm f, String movementType, String reason) {
        Medicine med = medicines.findById(f.getMedicineId()).orElseThrow(() -> new BusinessRuleException("Medicine not found."));
        if (!f.getExpiryDate().isAfter(LocalDate.now(clock))) { throw new BusinessRuleException("Expiry date must be in the future."); }
        if (f.getManufacturingDate() != null && !f.getManufacturingDate().isBefore(f.getExpiryDate())) { throw new BusinessRuleException("Manufacturing date must be before expiry."); }
        BigDecimal factor = units.factor(med.getId(), f.getUnit());
        BigDecimal base = UnitConversionService.toBase(factor, f.getQuantity());
        batches.lockByMedicineAndNumber(med.getId(), f.getBatchNumber().trim()).ifPresent(b -> { throw new BusinessRuleException("Batch " + b.getBatchNumber() + " already exists for this medicine."); });
        MedicineBatch b = new MedicineBatch();
        b.setMedicine(med);
        b.setBatchNumber(f.getBatchNumber().trim());
        b.setManufacturingDate(f.getManufacturingDate());
        b.setExpiryDate(f.getExpiryDate());
        b.setPurchasePrice(UnitConversionService.pricePerBase(f.getPurchasePrice(), factor));
        b.setMrp(UnitConversionService.pricePerBase(f.getMrp(), factor));
        b.setSellingPrice(UnitConversionService.pricePerBase(f.getSellingPrice() == null ? f.getMrp() : f.getSellingPrice(), factor));
        b.setAvailableQuantity(BigDecimal.ZERO);
        b.setReservedQuantity(BigDecimal.ZERO);
        b.setStatus(BatchStatus.ACTIVE);
        b = batches.save(b);
        ledger.move(b, movementType, base, "BATCH", b.getId(), CurrentUser.id(), reason);
        audit.log("BATCH_REGISTERED", "MedicineBatch", b.getId(), null,
                Map.of("medicine", med.getMedicineName(), "batch", b.getBatchNumber(), "baseQuantity", base, "expiry", b.getExpiryDate().toString()));
        return b;
    }

    @Transactional
    public void adjust(Long batchId, String type, BigDecimal delta, String reason) {
        if (!Set.of(Statuses.MV_ADJUSTMENT, Statuses.MV_DAMAGE).contains(type)) { throw new BusinessRuleException("Unsupported adjustment type."); }
        if (delta == null || delta.signum() == 0) { throw new BusinessRuleException("Enter a non-zero quantity."); }
        if (reason == null || reason.isBlank()) { throw new BusinessRuleException("A reason is required for stock adjustments."); }
        if (Statuses.MV_DAMAGE.equals(type) && delta.signum() > 0) { throw new BusinessRuleException("Damaged stock must be a negative quantity."); }
        MedicineBatch b = batches.lockById(batchId).orElseThrow(() -> new ResourceNotFoundException("Batch not found"));
        BigDecimal before = b.getAvailableQuantity();
        ledger.move(b, type, delta, "BATCH", batchId, CurrentUser.id(), reason.trim());
        audit.log("STOCK_ADJUSTED", "MedicineBatch", batchId, Map.of("available", before),
                Map.of("available", b.getAvailableQuantity(), "type", type, "reason", reason.trim()));
    }

    @Transactional
    public void changeStatus(Long batchId, BatchStatus status, String reason) {
        if (reason == null || reason.isBlank()) { throw new BusinessRuleException("A reason is required."); }
        MedicineBatch b = batches.lockById(batchId).orElseThrow(() -> new ResourceNotFoundException("Batch not found"));
        if (status == BatchStatus.ACTIVE && b.getExpiryDate().isBefore(LocalDate.now(clock))) { throw new BusinessRuleException("An expired batch cannot be made active."); }
        BatchStatus old = b.getStatus();
        b.setStatus(status);
        audit.log("BATCH_STATUS_CHANGED", "MedicineBatch", batchId, Map.of("status", old.name()), Map.of("status", status.name(), "reason", reason.trim()));
    }

    @Transactional
    public void updatePrices(Long batchId, String unit, BigDecimal mrp, BigDecimal selling) {
        MedicineBatch b = batches.lockById(batchId).orElseThrow(() -> new ResourceNotFoundException("Batch not found"));
        BigDecimal factor = units.factor(b.getMedicine().getId(), unit);
        BigDecimal newMrp = UnitConversionService.pricePerBase(mrp, factor);
        BigDecimal newSell = UnitConversionService.pricePerBase(selling, factor);
        if (newSell.compareTo(newMrp) > 0) { throw new BusinessRuleException("Selling price cannot exceed MRP."); }
        Map<String, Object> old = Map.of("mrpPerBase", b.getMrp(), "sellingPerBase", b.getSellingPrice());
        b.setMrp(newMrp);
        b.setSellingPrice(newSell);
        audit.log("PRICE_CHANGE", "MedicineBatch", batchId, old, Map.of("mrpPerBase", newMrp, "sellingPerBase", newSell));
    }

    /**
     * Opening-stock CSV import, all or nothing. Columns (header row required):
     * medicine OR barcode, batch_number, expiry_date (yyyy-mm-dd), quantity, unit, purchase_price, mrp, [manufacturing_date].
     * Prices and quantity are per the given unit. Returns row errors; when any exist nothing is imported.
     */
    @Transactional
    public List<String> importOpeningStock(byte[] csv) {
        List<String[]> rows = CsvParser.parse(new String(csv, StandardCharsets.UTF_8));
        List<String> errors = new ArrayList<>();
        if (rows.size() < 2) { return List.of("The file has no data rows."); }
        Map<String, Integer> col = new HashMap<>();
        String[] header = rows.get(0);
        for (int i = 0; i < header.length; i++) { col.put(header[i].trim().toLowerCase(), i); }
        for (String need : new String[]{"batch_number", "expiry_date", "quantity", "unit", "purchase_price", "mrp"}) {
            if (!col.containsKey(need)) { errors.add("Missing column: " + need); }
        }
        if (!col.containsKey("medicine") && !col.containsKey("barcode")) { errors.add("Provide a 'medicine' or 'barcode' column."); }
        if (!errors.isEmpty()) { return errors; }
        List<BatchForm> forms = new ArrayList<>();
        for (int r = 1; r < rows.size(); r++) {
            String[] row = rows.get(r);
            try {
                Medicine m = null;
                String barcode = cell(row, col, "barcode");
                if (!barcode.isEmpty()) { m = medicines.findByBarcode(barcode).orElse(null); }
                if (m == null && !cell(row, col, "medicine").isEmpty()) { m = medicines.findFirstByMedicineNameIgnoreCase(cell(row, col, "medicine")).orElse(null); }
                if (m == null) { throw new BusinessRuleException("medicine not found"); }
                BatchForm f = new BatchForm();
                f.setMedicineId(m.getId());
                f.setBatchNumber(cell(row, col, "batch_number"));
                f.setExpiryDate(LocalDate.parse(cell(row, col, "expiry_date")));
                String mfg = cell(row, col, "manufacturing_date");
                if (!mfg.isEmpty()) { f.setManufacturingDate(LocalDate.parse(mfg)); }
                f.setUnit(cell(row, col, "unit"));
                f.setQuantity(new BigDecimal(cell(row, col, "quantity")));
                f.setPurchasePrice(new BigDecimal(cell(row, col, "purchase_price")));
                f.setMrp(new BigDecimal(cell(row, col, "mrp")));
                if (f.getBatchNumber().isEmpty()) { throw new BusinessRuleException("batch_number is empty"); }
                forms.add(f);
            } catch (RuntimeException e) {
                errors.add("Row " + (r + 1) + ": " + e.getMessage());
            }
        }
        if (!errors.isEmpty()) { return errors; }
        try {
            for (BatchForm f : forms) { createBatch(f, Statuses.MV_OPENING, "CSV opening stock import"); }
        } catch (BusinessRuleException e) {
            throw new BusinessRuleException("Import stopped, nothing was saved: " + e.getMessage());
        }
        audit.log("OPENING_STOCK_IMPORTED", "MedicineBatch", null, null, Map.of("batches", forms.size()));
        return List.of();
    }

    private static String cell(String[] row, Map<String, Integer> col, String name) {
        Integer i = col.get(name);
        return i == null || i >= row.length ? "" : row[i].trim();
    }
}
