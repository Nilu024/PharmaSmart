package com.pharmasmart.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.pharmasmart.constants.BatchStatus;
import com.pharmasmart.constants.Statuses;
import com.pharmasmart.dto.PurchaseOrderForm;
import com.pharmasmart.dto.ReceiptForm;
import com.pharmasmart.entity.*;
import com.pharmasmart.exception.BusinessRuleException;
import com.pharmasmart.exception.ResourceNotFoundException;
import com.pharmasmart.repository.*;
import com.pharmasmart.security.CurrentUser;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PurchaseService {
    private final PurchaseOrderRepository orders;
    private final PurchaseOrderItemRepository orderItems;
    private final GoodsReceiptRepository receipts;
    private final GoodsReceiptItemRepository receiptItems;
    private final SupplierRepository suppliers;
    private final MedicineRepository medicines;
    private final MedicineBatchRepository batches;
    private final UserRepository users;
    private final UnitConversionService units;
    private final StockLedgerService ledger;
    private final SequenceService sequences;
    private final AuditService audit;
    private final NotificationService notifications;
    private final Clock clock;

    public PurchaseService(PurchaseOrderRepository orders, PurchaseOrderItemRepository orderItems, GoodsReceiptRepository receipts,
                           GoodsReceiptItemRepository receiptItems, SupplierRepository suppliers, MedicineRepository medicines,
                           MedicineBatchRepository batches, UserRepository users, UnitConversionService units, StockLedgerService ledger,
                           SequenceService sequences, AuditService audit, NotificationService notifications, Clock businessClock) {
        this.orders = orders; this.orderItems = orderItems; this.receipts = receipts; this.receiptItems = receiptItems;
        this.suppliers = suppliers; this.medicines = medicines; this.batches = batches; this.users = users; this.units = units;
        this.ledger = ledger; this.sequences = sequences; this.audit = audit; this.notifications = notifications; this.clock = businessClock;
    }

    public record Detail(PurchaseOrder order, List<PurchaseOrderItem> items, List<GoodsReceipt> receipts) { }

    @Transactional(readOnly = true)
    public Page<PurchaseOrder> list(int page) {
        Page<PurchaseOrder> p = orders.findAllByOrderByIdDesc(PageRequest.of(Math.max(page, 0), 15));
        p.forEach(o -> o.getSupplier().getSupplierName());
        return p;
    }

    @Transactional(readOnly = true)
    public Detail detail(Long id) {
        PurchaseOrder o = orders.findById(id).orElseThrow(() -> new ResourceNotFoundException("Purchase order " + id + " not found"));
        o.getSupplier().getSupplierName();
        List<PurchaseOrderItem> items = orderItems.findByPurchaseOrderIdOrderByIdAsc(id);
        items.forEach(i -> i.getMedicine().getMedicineName());
        return new Detail(o, items, receipts.findByPurchaseOrderIdOrderByIdDesc(id));
    }

    @Transactional(readOnly = true)
    public List<Supplier> activeSuppliers() { return suppliers.findByStatusOrderBySupplierName(Statuses.ACTIVE); }

    @Transactional(readOnly = true)
    public List<Medicine> activeMedicines() { return medicines.findByStatusOrderByMedicineName(Statuses.ACTIVE); }

    @Transactional
    public PurchaseOrder create(PurchaseOrderForm f) {
        List<PurchaseOrderForm.ItemRow> rows = f.getItems().stream().filter(r -> r.getMedicineId() != null).toList();
        if (rows.isEmpty()) { throw new BusinessRuleException("Add at least one medicine."); }
        PurchaseOrder o = new PurchaseOrder();
        o.setSupplier(suppliers.findById(f.getSupplierId()).orElseThrow(() -> new BusinessRuleException("Supplier not found.")));
        o.setOrderNumber(sequences.next(SequenceService.PURCHASE_ORDER));
        o.setOrderDate(LocalDate.now(clock));
        o.setExpectedDeliveryDate(f.getExpectedDeliveryDate());
        o.setStatus(Statuses.DRAFT);
        o.setCreatedBy(users.getReferenceById(CurrentUser.id()));
        o.setTotalAmount(BigDecimal.ZERO);
        o = orders.save(o);
        BigDecimal total = BigDecimal.ZERO;
        for (PurchaseOrderForm.ItemRow r : rows) {
            if (r.getQuantity() == null || r.getQuantity().signum() <= 0 || r.getUnitPrice() == null || r.getUnitPrice().signum() < 0) {
                throw new BusinessRuleException("Every line needs a quantity above zero and a price.");
            }
            Medicine m = medicines.findById(r.getMedicineId()).orElseThrow(() -> new BusinessRuleException("Medicine not found."));
            BigDecimal factor = units.factor(m.getId(), r.getUnit());
            BigDecimal tax = r.getTaxRate() == null ? m.getGstRate() : r.getTaxRate();
            PurchaseOrderItem i = new PurchaseOrderItem();
            i.setPurchaseOrder(o); i.setMedicine(m); i.setUnitName(r.getUnit().trim().toUpperCase());
            i.setOrderedUnitQuantity(r.getQuantity());
            i.setOrderedQuantity(UnitConversionService.toBase(factor, r.getQuantity()));
            i.setUnitPurchasePrice(UnitConversionService.pricePerBase(r.getUnitPrice(), factor));
            i.setExpectedMrp(r.getExpectedMrp() == null ? null : UnitConversionService.pricePerBase(r.getExpectedMrp(), factor));
            i.setTaxRate(tax);
            BigDecimal line = r.getQuantity().multiply(r.getUnitPrice()).multiply(BigDecimal.ONE.add(tax.divide(BigDecimal.valueOf(100)))).setScale(2, RoundingMode.HALF_UP);
            i.setTotalAmount(line);
            orderItems.save(i);
            total = total.add(line);
        }
        o.setTotalAmount(total);
        audit.log("PURCHASE_ORDER_CREATED", "PurchaseOrder", o.getId(), null, Map.of("number", o.getOrderNumber(), "total", total));
        return o;
    }

    @Transactional
    public void place(Long id) {
        PurchaseOrder o = orders.findById(id).orElseThrow(() -> new ResourceNotFoundException("Purchase order not found"));
        if (!Statuses.DRAFT.equals(o.getStatus())) { throw new BusinessRuleException("Only draft orders can be placed."); }
        o.setStatus(Statuses.ORDERED);
        audit.log("PURCHASE_ORDER_PLACED", "PurchaseOrder", id, Map.of("status", Statuses.DRAFT), Map.of("status", Statuses.ORDERED));
    }

    @Transactional
    public void cancel(Long id) {
        PurchaseOrder o = orders.findById(id).orElseThrow(() -> new ResourceNotFoundException("Purchase order not found"));
        if (!receipts.findByPurchaseOrderIdOrderByIdDesc(id).isEmpty()) { throw new BusinessRuleException("Orders with receipts cannot be cancelled."); }
        if (Statuses.CANCELLED.equals(o.getStatus())) { return; }
        String old = o.getStatus();
        o.setStatus(Statuses.CANCELLED);
        audit.log("PURCHASE_ORDER_CANCELLED", "PurchaseOrder", id, Map.of("status", old), Map.of("status", Statuses.CANCELLED));
    }

    /** Receives goods: creates or tops up batches, writes stock movements, and updates the order status. */
    @Transactional
    public GoodsReceipt receive(Long poId, ReceiptForm f) {
        PurchaseOrder po = orders.findById(poId).orElseThrow(() -> new ResourceNotFoundException("Purchase order not found"));
        if (!Statuses.ORDERED.equals(po.getStatus()) && !Statuses.PARTIALLY_RECEIVED.equals(po.getStatus())) {
            throw new BusinessRuleException("Only placed orders can receive goods.");
        }
        List<ReceiptForm.Row> rows = f.getRows().stream().filter(r -> r.getReceivedQuantity() != null && r.getReceivedQuantity().signum() > 0).toList();
        if (rows.isEmpty()) { throw new BusinessRuleException("Enter a received quantity on at least one line."); }
        LocalDate today = LocalDate.now(clock);
        GoodsReceipt gr = new GoodsReceipt();
        gr.setReceiptNumber(sequences.next(SequenceService.GOODS_RECEIPT));
        gr.setPurchaseOrder(po);
        gr.setSupplierInvoiceNumber(f.getSupplierInvoiceNumber() == null || f.getSupplierInvoiceNumber().isBlank() ? null : f.getSupplierInvoiceNumber().trim());
        gr.setReceivedDate(f.getReceivedDate() == null ? today : f.getReceivedDate());
        gr.setReceivedBy(users.getReferenceById(CurrentUser.id()));
        gr.setStatus(Statuses.RECEIVED);
        gr.setTotalReceivedValue(BigDecimal.ZERO);
        gr = receipts.save(gr);
        BigDecimal value = BigDecimal.ZERO;
        for (ReceiptForm.Row r : rows) {
            PurchaseOrderItem poi = orderItems.findById(r.getPoItemId()).filter(i -> i.getPurchaseOrder().getId().equals(poId))
                    .orElseThrow(() -> new BusinessRuleException("Line does not belong to this order."));
            if (r.getBatchNumber() == null || r.getBatchNumber().isBlank() || r.getExpiryDate() == null) {
                throw new BusinessRuleException("Batch number and expiry date are required for " + poi.getMedicine().getMedicineName() + ".");
            }
            if (!r.getExpiryDate().isAfter(today)) { throw new BusinessRuleException("Batch " + r.getBatchNumber() + " is already expired and cannot be received."); }
            BigDecimal accepted = r.getAcceptedQuantity() == null ? r.getReceivedQuantity() : r.getAcceptedQuantity();
            if (accepted.signum() < 0 || accepted.compareTo(r.getReceivedQuantity()) > 0) { throw new BusinessRuleException("Accepted quantity must be between 0 and the received quantity."); }
            if (r.getUnitPrice() == null || r.getMrp() == null) { throw new BusinessRuleException("Purchase price and MRP are required."); }
            Medicine med = poi.getMedicine();
            BigDecimal factor = units.factor(med.getId(), poi.getUnitName());
            BigDecimal recvBase = UnitConversionService.toBase(factor, r.getReceivedQuantity());
            BigDecimal accBase = accepted.signum() == 0 ? BigDecimal.ZERO.setScale(3) : UnitConversionService.toBase(factor, accepted);
            BigDecimal priceBase = UnitConversionService.pricePerBase(r.getUnitPrice(), factor);
            BigDecimal mrpBase = UnitConversionService.pricePerBase(r.getMrp(), factor);

            MedicineBatch batch = null;
            if (accBase.signum() > 0) {
                batch = batches.lockByMedicineAndNumber(med.getId(), r.getBatchNumber().trim()).orElse(null);
                if (batch == null) {
                    batch = new MedicineBatch();
                    batch.setMedicine(med); batch.setBatchNumber(r.getBatchNumber().trim());
                    batch.setManufacturingDate(r.getManufacturingDate()); batch.setExpiryDate(r.getExpiryDate());
                    batch.setPurchasePrice(priceBase); batch.setMrp(mrpBase); batch.setSellingPrice(mrpBase);
                    batch.setAvailableQuantity(BigDecimal.ZERO); batch.setReservedQuantity(BigDecimal.ZERO);
                    batch.setStatus(BatchStatus.ACTIVE);
                    batch = batches.save(batch);
                } else if (!batch.getExpiryDate().equals(r.getExpiryDate())) {
                    throw new BusinessRuleException("Batch " + batch.getBatchNumber() + " already exists with a different expiry date.");
                } else if (batch.getMrp().compareTo(mrpBase) != 0) {
                    audit.log("PRICE_CHANGE", "MedicineBatch", batch.getId(), Map.of("mrpPerBase", batch.getMrp()), Map.of("mrpPerBase", mrpBase));
                    batch.setMrp(mrpBase);
                    if (batch.getSellingPrice().compareTo(mrpBase) > 0) { batch.setSellingPrice(mrpBase); }
                }
                ledger.move(batch, Statuses.MV_PURCHASE, accBase, "GOODS_RECEIPT", gr.getId(), CurrentUser.id(), gr.getReceiptNumber());
            }
            GoodsReceiptItem gi = new GoodsReceiptItem();
            gi.setGoodsReceipt(gr); gi.setPurchaseOrderItem(poi); gi.setMedicine(med);
            gi.setBatchNumber(r.getBatchNumber().trim()); gi.setManufacturingDate(r.getManufacturingDate()); gi.setExpiryDate(r.getExpiryDate());
            gi.setReceivedQuantity(recvBase); gi.setAcceptedQuantity(accBase); gi.setRejectedQuantity(recvBase.subtract(accBase));
            gi.setPurchasePrice(priceBase); gi.setMrp(mrpBase); gi.setBatch(batch);
            receiptItems.save(gi);
            value = value.add(accBase.multiply(priceBase).setScale(2, RoundingMode.HALF_UP));
        }
        gr.setTotalReceivedValue(value);
        receiptItems.flush();
        boolean complete = orderItems.findByPurchaseOrderIdOrderByIdAsc(poId).stream()
                .allMatch(i -> receiptItems.acceptedFor(i.getId()).compareTo(i.getOrderedQuantity()) >= 0);
        po.setStatus(complete ? Statuses.RECEIVED : Statuses.PARTIALLY_RECEIVED);
        audit.log("GOODS_RECEIVED", "GoodsReceipt", gr.getId(), null, Map.of("receipt", gr.getReceiptNumber(), "order", po.getOrderNumber(), "value", value));
        notifications.notifyAll("PURCHASE", "Goods received", gr.getReceiptNumber() + " against " + po.getOrderNumber() + " (" + po.getSupplier().getSupplierName() + ")", "GOODS_RECEIPT", gr.getId());
        return gr;
    }

    /** Pre-filled receipt form: one row per order line with the outstanding quantity. */
    @Transactional(readOnly = true)
    public ReceiptForm blankReceipt(Long poId) {
        ReceiptForm f = new ReceiptForm();
        f.setReceivedDate(LocalDate.now(clock));
        List<ReceiptForm.Row> rows = new ArrayList<>();
        for (PurchaseOrderItem i : orderItems.findByPurchaseOrderIdOrderByIdAsc(poId)) {
            BigDecimal factor = units.factor(i.getMedicine().getId(), i.getUnitName());
            BigDecimal outstandingBase = i.getOrderedQuantity().subtract(receiptItems.acceptedFor(i.getId()));
            ReceiptForm.Row r = new ReceiptForm.Row();
            r.setPoItemId(i.getId());
            r.setReceivedQuantity(outstandingBase.signum() > 0 ? UnitConversionService.fromBase(factor, outstandingBase).stripTrailingZeros() : null);
            r.setUnitPrice(UnitConversionService.unitPrice(i.getUnitPurchasePrice(), factor));
            r.setMrp(i.getExpectedMrp() == null ? null : UnitConversionService.unitPrice(i.getExpectedMrp(), factor));
            rows.add(r);
        }
        f.setRows(rows);
        return f;
    }
}
