package com.pharmasmart.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.pharmasmart.constants.BatchStatus;
import com.pharmasmart.constants.Statuses;
import com.pharmasmart.dto.PurchaseReturnForm;
import com.pharmasmart.dto.SalesReturnForm;
import com.pharmasmart.entity.*;
import com.pharmasmart.exception.BusinessRuleException;
import com.pharmasmart.exception.ResourceNotFoundException;
import com.pharmasmart.repository.*;
import com.pharmasmart.security.CurrentUser;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Customer returns (with restocking approval) and returns to suppliers; every stock change goes through the ledger. */
@Service
public class ReturnsService {
    private final SalesReturnRepository salesReturns;
    private final SalesReturnItemRepository salesReturnItems;
    private final PurchaseReturnRepository purchaseReturns;
    private final PurchaseReturnItemRepository purchaseReturnItems;
    private final SaleRepository sales;
    private final SaleItemRepository saleItems;
    private final SupplierRepository suppliers;
    private final MedicineBatchRepository batches;
    private final UserRepository users;
    private final UnitConversionService units;
    private final StockLedgerService ledger;
    private final SequenceService sequences;
    private final AuditService audit;
    private final Clock clock;

    public ReturnsService(SalesReturnRepository salesReturns, SalesReturnItemRepository salesReturnItems, PurchaseReturnRepository purchaseReturns,
                          PurchaseReturnItemRepository purchaseReturnItems, SaleRepository sales, SaleItemRepository saleItems,
                          SupplierRepository suppliers, MedicineBatchRepository batches, UserRepository users, UnitConversionService units,
                          StockLedgerService ledger, SequenceService sequences, AuditService audit, Clock businessClock) {
        this.salesReturns = salesReturns; this.salesReturnItems = salesReturnItems; this.purchaseReturns = purchaseReturns;
        this.purchaseReturnItems = purchaseReturnItems; this.sales = sales; this.saleItems = saleItems; this.suppliers = suppliers;
        this.batches = batches; this.users = users; this.units = units; this.ledger = ledger; this.sequences = sequences;
        this.audit = audit; this.clock = businessClock;
    }

    public record SalesReturnDetail(SalesReturn header, List<SalesReturnItem> items) { }
    public record PurchaseReturnDetail(PurchaseReturn header, List<PurchaseReturnItem> items) { }

    @Transactional(readOnly = true)
    public Page<SalesReturn> recentSalesReturns(int page) {
        Page<SalesReturn> p = salesReturns.recent(PageRequest.of(Math.max(page, 0), 10));
        return p;
    }

    @Transactional(readOnly = true)
    public Page<PurchaseReturn> recentPurchaseReturns(int page) { return purchaseReturns.recent(PageRequest.of(Math.max(page, 0), 10)); }

    @Transactional(readOnly = true)
    public SalesReturnDetail salesReturn(Long id) {
        SalesReturn r = salesReturns.findById(id).orElseThrow(() -> new ResourceNotFoundException("Return not found"));
        r.getSale().getInvoiceNumber();
        return new SalesReturnDetail(r, salesReturnItems.findByReturn(id));
    }

    @Transactional(readOnly = true)
    public PurchaseReturnDetail purchaseReturn(Long id) {
        PurchaseReturn r = purchaseReturns.findById(id).orElseThrow(() -> new ResourceNotFoundException("Return not found"));
        r.getSupplier().getSupplierName();
        return new PurchaseReturnDetail(r, purchaseReturnItems.findByReturn(id));
    }

    /** Sold lines of an invoice with the quantity still returnable, for the return form. */
    public record Returnable(SaleItem item, BigDecimal remainingBase) { }

    @Transactional(readOnly = true)
    public List<Returnable> returnable(Long saleId) {
        return saleItems.findBySale(saleId).stream()
                .map(i -> new Returnable(i, i.getBaseQuantity().subtract(salesReturnItems.returnedQuantity(i.getId())))).toList();
    }

    @Transactional(readOnly = true)
    public Sale sale(Long id) {
        Sale s = sales.findById(id).orElseThrow(() -> new ResourceNotFoundException("Invoice not found"));
        s.getInvoiceNumber();
        return s;
    }

    @Transactional
    public SalesReturn createSalesReturn(SalesReturnForm f) {
        Sale sale = sales.findById(f.getSaleId()).orElseThrow(() -> new BusinessRuleException("Invoice not found."));
        if (f.getReason() == null || f.getReason().isBlank()) { throw new BusinessRuleException("A return reason is required."); }
        List<SalesReturnForm.Row> rows = f.getRows().stream().filter(r -> r.getQuantity() != null && r.getQuantity().signum() > 0).toList();
        if (rows.isEmpty()) { throw new BusinessRuleException("Enter a quantity to return on at least one line."); }
        SalesReturn sr = new SalesReturn();
        sr.setReturnNumber(sequences.next(SequenceService.SALES_RETURN));
        sr.setSale(sale);
        sr.setReturnedBy(users.getReferenceById(CurrentUser.id()));
        sr.setReturnDate(LocalDateTime.now(clock));
        sr.setReason(f.getReason().trim());
        sr.setStatus(Statuses.PENDING);
        sr.setTotalRefund(BigDecimal.ZERO);
        sr = salesReturns.save(sr);
        BigDecimal refund = BigDecimal.ZERO;
        for (SalesReturnForm.Row r : rows) {
            SaleItem item = saleItems.findById(r.getSaleItemId()).filter(i -> i.getSale().getId().equals(sale.getId()))
                    .orElseThrow(() -> new BusinessRuleException("Line does not belong to this invoice."));
            BigDecimal perUnitBase = item.getBaseQuantity().divide(item.getQuantity(), 6, RoundingMode.HALF_UP);
            BigDecimal retBase = r.getQuantity().multiply(perUnitBase).setScale(3, RoundingMode.HALF_UP);
            BigDecimal remaining = item.getBaseQuantity().subtract(salesReturnItems.returnedQuantity(item.getId()));
            if (retBase.compareTo(remaining) > 0) { throw new BusinessRuleException("Cannot return more than was sold and not yet returned."); }
            BigDecimal share = item.getTotalAmount().multiply(retBase).divide(item.getBaseQuantity(), 2, RoundingMode.HALF_UP);
            SalesReturnItem ri = new SalesReturnItem();
            ri.setSalesReturn(sr); ri.setSaleItem(item); ri.setBatch(item.getBatch()); ri.setReturnQuantity(retBase);
            ri.setItemCondition(r.getCondition() == null || r.getCondition().isBlank() ? "GOOD" : r.getCondition().trim().toUpperCase());
            ri.setRestockQuantity(BigDecimal.ZERO);
            salesReturnItems.save(ri);
            refund = refund.add(share);
        }
        sr.setTotalRefund(refund);
        audit.log("SALES_RETURN_CREATED", "SalesReturn", sr.getId(), null, Map.of("number", sr.getReturnNumber(), "refund", refund, "invoice", sale.getInvoiceNumber()));
        return sr;
    }

    /** Pharmacist approval: decides how much of each returned item goes back on the shelf. */
    @Transactional
    public void approveSalesReturn(Long id, Map<Long, BigDecimal> restockByItem) {
        SalesReturn sr = salesReturns.findById(id).orElseThrow(() -> new ResourceNotFoundException("Return not found"));
        if (!Statuses.PENDING.equals(sr.getStatus())) { throw new BusinessRuleException("This return has already been processed."); }
        LocalDate today = LocalDate.now(clock);
        for (SalesReturnItem ri : salesReturnItems.findByReturn(id)) {
            BigDecimal wanted = restockByItem.getOrDefault(ri.getId(), "GOOD".equals(ri.getItemCondition()) ? ri.getReturnQuantity() : BigDecimal.ZERO);
            if (wanted.signum() < 0 || wanted.compareTo(ri.getReturnQuantity()) > 0) { throw new BusinessRuleException("Restock quantity must be between 0 and the returned quantity."); }
            if (wanted.signum() > 0) {
                MedicineBatch b = batches.lockById(ri.getBatch().getId()).orElseThrow();
                if (b.getStatus() == BatchStatus.RECALLED || b.getStatus() == BatchStatus.QUARANTINED || b.getExpiryDate().isBefore(today)) {
                    throw new BusinessRuleException("Batch " + b.getBatchNumber() + " is expired, recalled or quarantined: set its restock quantity to 0.");
                }
                ledger.move(b, Statuses.MV_RETURN, wanted, "SALES_RETURN", sr.getId(), CurrentUser.id(), sr.getReturnNumber());
            }
            ri.setRestockQuantity(wanted);
        }
        sr.setStatus(Statuses.COMPLETED);
        audit.log("SALES_RETURN_APPROVED", "SalesReturn", id, Map.of("status", Statuses.PENDING), Map.of("status", Statuses.COMPLETED, "refund", sr.getTotalRefund()));
    }

    @Transactional
    public void rejectSalesReturn(Long id, String reason) {
        SalesReturn sr = salesReturns.findById(id).orElseThrow(() -> new ResourceNotFoundException("Return not found"));
        if (!Statuses.PENDING.equals(sr.getStatus())) { throw new BusinessRuleException("This return has already been processed."); }
        sr.setStatus(Statuses.REJECTED);
        audit.log("SALES_RETURN_REJECTED", "SalesReturn", id, Map.of("status", Statuses.PENDING), Map.of("status", Statuses.REJECTED, "reason", reason == null ? "" : reason));
    }

    @Transactional
    public PurchaseReturn createPurchaseReturn(PurchaseReturnForm f) {
        List<PurchaseReturnForm.Row> rows = f.getRows().stream().filter(r -> r.getBatchId() != null && r.getQuantity() != null && r.getQuantity().signum() > 0).toList();
        if (rows.isEmpty()) { throw new BusinessRuleException("Add at least one batch to return."); }
        List<Long> batchIds = new ArrayList<>(rows.stream().map(PurchaseReturnForm.Row::getBatchId).distinct().sorted().toList());
        PurchaseReturn pr = new PurchaseReturn();
        pr.setSupplier(suppliers.findById(f.getSupplierId()).orElseThrow(() -> new BusinessRuleException("Supplier not found.")));
        pr.setReturnNumber(sequences.next(SequenceService.PURCHASE_RETURN));
        pr.setReturnDate(LocalDate.now(clock));
        pr.setReason(f.getReason());
        pr.setStatus(Statuses.COMPLETED);
        pr.setTotalAmount(BigDecimal.ZERO);
        pr = purchaseReturns.save(pr);
        BigDecimal total = BigDecimal.ZERO;
        for (Long bid : batchIds) { batches.lockById(bid); }   // consistent lock order
        for (PurchaseReturnForm.Row r : rows) {
            MedicineBatch b = batches.lockById(r.getBatchId()).orElseThrow(() -> new BusinessRuleException("Batch not found."));
            BigDecimal base = UnitConversionService.toBase(units.factor(b.getMedicine().getId(), r.getUnit()), r.getQuantity());
            BigDecimal line = base.multiply(b.getPurchasePrice()).setScale(2, RoundingMode.HALF_UP);
            ledger.move(b, Statuses.MV_PURCHASE_RETURN, base.negate(), "PURCHASE_RETURN", pr.getId(), CurrentUser.id(), pr.getReturnNumber());
            PurchaseReturnItem pi = new PurchaseReturnItem();
            pi.setPurchaseReturn(pr); pi.setBatch(b); pi.setQuantity(base); pi.setUnitPrice(b.getPurchasePrice()); pi.setTotalAmount(line);
            purchaseReturnItems.save(pi);
            total = total.add(line);
        }
        pr.setTotalAmount(total);
        audit.log("PURCHASE_RETURN_CREATED", "PurchaseReturn", pr.getId(), null, Map.of("number", pr.getReturnNumber(), "total", total));
        return pr;
    }

    /** Used by the expiry workflow: returns the whole remaining stock of one batch to its supplier. */
    @Transactional
    public PurchaseReturn returnWholeBatch(Long supplierId, Long batchId, String reason) {
        MedicineBatch b = batches.findById(batchId).orElseThrow(() -> new BusinessRuleException("Batch not found."));
        PurchaseReturnForm f = new PurchaseReturnForm();
        f.setSupplierId(supplierId);
        f.setReason(reason);
        PurchaseReturnForm.Row r = new PurchaseReturnForm.Row();
        r.setBatchId(batchId);
        r.setUnit(units.unitsOf(b.getMedicine().getId()).get(0).getUnitName());   // smallest unit (factor 1)
        r.setQuantity(b.getAvailableQuantity());
        f.getRows().add(r);
        return createPurchaseReturn(f);
    }
}
