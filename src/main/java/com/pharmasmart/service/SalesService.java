package com.pharmasmart.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

import com.pharmasmart.constants.Roles;
import com.pharmasmart.constants.SettingKeys;
import com.pharmasmart.constants.Statuses;
import com.pharmasmart.dto.CheckoutRequest;
import com.pharmasmart.dto.CheckoutResult;
import com.pharmasmart.entity.*;
import com.pharmasmart.exception.BusinessRuleException;
import com.pharmasmart.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Processes a sale in ONE transaction: idempotency check, validation, restricted-drug gate, row locks,
 * FEFO allocation, batch deduction, sale + items + payments, stock movements, FEFO overrides and the
 * restricted drug register. Any failure rolls everything back.
 *
 * Lock order is deterministic (medicine id ascending, then expiry date, then batch id) and the document
 * number counter is locked last, which keeps concurrent sales from deadlocking.
 */
@Service
public class SalesService {

    private static final Set<String> METHODS = Set.of("CASH", "UPI", "CARD");

    private final SaleRepository sales;
    private final SaleItemRepository saleItems;
    private final PaymentRepository payments;
    private final MedicineRepository medicines;
    private final MedicineBatchRepository batches;
    private final CustomerRepository customers;
    private final UserRepository users;
    private final PrescriptionRepository prescriptions;
    private final PrescriptionItemRepository prescriptionItems;
    private final FefoOverrideRepository overrides;
    private final RestrictedDrugRegisterRepository register;
    private final UnitConversionService units;
    private final StockLedgerService ledger;
    private final SequenceService sequences;
    private final AuditService audit;
    private final SystemSettingsService settings;
    private final Clock clock;

    public SalesService(SaleRepository sales, SaleItemRepository saleItems, PaymentRepository payments,
                        MedicineRepository medicines, MedicineBatchRepository batches, CustomerRepository customers,
                        UserRepository users, PrescriptionRepository prescriptions, PrescriptionItemRepository prescriptionItems,
                        FefoOverrideRepository overrides, RestrictedDrugRegisterRepository register,
                        UnitConversionService units, StockLedgerService ledger, SequenceService sequences,
                        AuditService audit, SystemSettingsService settings, Clock businessClock) {
        this.sales = sales; this.saleItems = saleItems; this.payments = payments; this.medicines = medicines;
        this.batches = batches; this.customers = customers; this.users = users; this.prescriptions = prescriptions;
        this.prescriptionItems = prescriptionItems; this.overrides = overrides; this.register = register;
        this.units = units; this.ledger = ledger; this.sequences = sequences; this.audit = audit;
        this.settings = settings; this.clock = businessClock;
    }

    /** One slice of a billed line: the part drawn from a single batch. */
    private record Slice(MedicineBatch batch, BigDecimal baseQty, BigDecimal unitQty, BigDecimal unitPrice) { }

    private record LinePlan(CheckoutRequest.Line line, Medicine medicine, BigDecimal factor, List<Slice> slices,
                            Long suggestedBatchId, boolean override) { }

    @Transactional
    public CheckoutResult process(CheckoutRequest req, Long userId) {
        // 1. idempotency: a repeated submit returns the original sale
        Optional<Sale> existing = sales.findByIdempotencyKey(req.idempotencyKey());
        if (existing.isPresent()) {
            return result(existing.get(), true);
        }

        // 2. validate request, customer, user
        User user = users.findById(userId).orElseThrow(() -> new BusinessRuleException("Unknown user."));
        boolean pharmacist = user.getRoles().stream()
                .anyMatch(r -> Roles.PHARMACIST.equals(r.getRoleName()) || Roles.ADMIN.equals(r.getRoleName()));
        Customer customer = req.customerId() == null ? null
                : customers.findById(req.customerId()).orElseThrow(() -> new BusinessRuleException("Customer not found."));
        LocalDateTime now = LocalDateTime.now(clock);
        LocalDate today = now.toLocalDate();
        boolean interState = isInterState(customer);

        Map<Long, Medicine> meds = medicines.findAllById(
                req.lines().stream().map(CheckoutRequest.Line::medicineId).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(Medicine::getId, m -> m));
        for (CheckoutRequest.Line l : req.lines()) {
            Medicine m = meds.get(l.medicineId());
            if (m == null || !Statuses.ACTIVE.equals(m.getStatus())) {
                throw new BusinessRuleException("Medicine " + l.medicineId() + " is not available for sale.");
            }
        }

        // 3. restricted-drug gate (Schedule H, H1, X): no billing until prescription details are recorded
        Prescription rx = checkRestricted(req, meds, customer, pharmacist, today);

        // 4. lock eligible batches, medicine id ascending (consistent lock order)
        Map<Long, List<MedicineBatch>> locked = new HashMap<>();
        for (Long medicineId : new TreeSet<>(meds.keySet())) {
            locked.put(medicineId, batches.lockEligible(medicineId, today));
        }

        // 5. FEFO allocation per line (in memory, over the locked rows)
        Map<Long, BigDecimal> consumed = new HashMap<>();
        List<LinePlan> plans = new ArrayList<>();
        for (CheckoutRequest.Line line : req.lines()) {
            plans.add(plan(line, meds.get(line.medicineId()), locked.get(line.medicineId()), consumed, pharmacist));
        }

        // 6. money, per slice
        List<SaleItem> items = new ArrayList<>();
        List<LinePlan> itemPlan = new ArrayList<>();
        BigDecimal subtotal = BigDecimal.ZERO, discount = BigDecimal.ZERO, tax = BigDecimal.ZERO, grand = BigDecimal.ZERO;
        for (LinePlan p : plans) {
            BigDecimal gross = p.slices().stream().map(s -> s.unitPrice().multiply(s.unitQty()).setScale(2, RoundingMode.HALF_UP))
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal pct = p.line().discountPercent() == null ? BigDecimal.ZERO : p.line().discountPercent();
            BigDecimal lineDiscount = GstCalculator.percentOf(gross, pct);
            BigDecimal discountLeft = lineDiscount;
            for (int i = 0; i < p.slices().size(); i++) {
                Slice s = p.slices().get(i);
                BigDecimal sliceGross = s.unitPrice().multiply(s.unitQty()).setScale(2, RoundingMode.HALF_UP);
                BigDecimal sliceDiscount = i == p.slices().size() - 1 ? discountLeft
                        : gross.signum() == 0 ? BigDecimal.ZERO
                        : lineDiscount.multiply(sliceGross).divide(gross, 2, RoundingMode.HALF_UP);
                discountLeft = discountLeft.subtract(sliceDiscount);
                GstCalculator.Result g = GstCalculator.fromInclusive(sliceGross.subtract(sliceDiscount), p.medicine().getGstRate(), interState);
                SaleItem it = new SaleItem();
                it.setMedicine(p.medicine());
                it.setBatch(s.batch());
                it.setUnitSold(p.line().unit().trim().toUpperCase());
                it.setQuantity(s.unitQty());
                it.setBaseQuantity(s.baseQty());
                it.setUnitPrice(s.unitPrice());
                it.setDiscountAmount(sliceDiscount);
                it.setTaxRate(p.medicine().getGstRate());
                it.setHsnCode(p.medicine().getHsnCode());
                it.setCgstAmount(g.cgst());
                it.setSgstAmount(g.sgst());
                it.setIgstAmount(g.igst());
                it.setTotalAmount(g.net());
                items.add(it);
                itemPlan.add(p);
                subtotal = subtotal.add(g.taxable());
                discount = discount.add(sliceDiscount);
                tax = tax.add(g.totalTax());
                grand = grand.add(g.net());
            }
        }

        List<CheckoutRequest.PaymentLine> pay = settlePayments(req.payments(), grand);

        // 7. document number (counter row locked last), then persist
        Sale sale = new Sale();
        sale.setInvoiceNumber(sequences.next(SequenceService.INVOICE));
        sale.setCustomer(customer);
        sale.setCashier(user);
        sale.setSaleDate(now);
        sale.setSubtotal(subtotal);
        sale.setDiscountAmount(discount);
        sale.setTaxAmount(tax);
        sale.setGrandTotal(grand);
        sale.setPaymentStatus(Statuses.PAID);
        sale.setSaleStatus(Statuses.COMPLETED);
        sale.setIdempotencyKey(req.idempotencyKey());
        sale = sales.saveAndFlush(sale);

        for (int i = 0; i < items.size(); i++) {
            SaleItem it = items.get(i);
            LinePlan p = itemPlan.get(i);
            it.setSale(sale);
            it = saleItems.save(it);
            MedicineBatch batch = it.getBatch();
            ledger.move(batch, Statuses.MV_SALE, it.getBaseQuantity().negate(), "SALE", sale.getId(), userId, sale.getInvoiceNumber());
            if (p.override() && !batch.getId().equals(p.suggestedBatchId())) {
                FefoOverride o = new FefoOverride();
                o.setSaleItem(it);
                o.setSuggestedBatch(batches.getReferenceById(p.suggestedBatchId()));
                o.setActualBatch(batch);
                o.setReason(p.line().overrideReason().trim());
                o.setApprovedBy(user);
                overrides.save(o);
                audit.log("FEFO_OVERRIDE", "SaleItem", it.getId(), Map.of("suggestedBatchId", p.suggestedBatchId()),
                        Map.of("actualBatchId", batch.getId(), "reason", o.getReason(), "invoice", sale.getInvoiceNumber()));
            }
            if (rx != null && p.medicine().getPrescriptionCategory() != null && p.medicine().getPrescriptionCategory().isRestricted()) {
                RestrictedDrugRegister r = new RestrictedDrugRegister();
                r.setSale(sale); r.setSaleItem(it); r.setPrescription(rx); r.setMedicine(p.medicine()); r.setBatch(batch);
                r.setPatientName(patientName(req, customer, rx));
                r.setPatientAddress(customer != null && customer.getAddress() != null ? customer.getAddress() : req.patientAddress());
                r.setPrescriberName(rx.getDoctorName());
                r.setPrescriberRegistrationNo(rx.getDoctorRegistrationNumber());
                r.setQuantityDispensed(it.getBaseQuantity());
                r.setDispensedBy(user);
                r.setDispensedAt(now);
                register.save(r);
                audit.log("RESTRICTED_DRUG_DISPENSED", "SaleItem", it.getId(), null,
                        Map.of("medicine", p.medicine().getMedicineName(), "schedule", p.medicine().getPrescriptionCategory().name(),
                                "batch", batch.getBatchNumber(), "baseQuantity", it.getBaseQuantity(), "prescription", rx.getPrescriptionNumber()));
            }
        }
        for (CheckoutRequest.PaymentLine pl : pay) {
            Payment pm = new Payment();
            pm.setSale(sale);
            pm.setPaymentMethod(pl.method().toUpperCase());
            pm.setAmount(pl.amount());
            pm.setTransactionReference(pl.reference());
            pm.setPaymentDate(now);
            pm.setPaymentStatus(Statuses.PAID);
            payments.save(pm);
        }
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("invoice", sale.getInvoiceNumber());
        summary.put("total", grand);
        summary.put("lines", items.size());
        audit.log("SALE_CREATED", "Sale", sale.getId(), null, summary);
        return result(sale, false);
    }

    private LinePlan plan(CheckoutRequest.Line line, Medicine med, List<MedicineBatch> eligible,
                          Map<Long, BigDecimal> consumed, boolean pharmacist) {
        BigDecimal factor = units.factor(med.getId(), line.unit());
        BigDecimal baseQty = UnitConversionService.toBase(factor, line.quantity());
        boolean override = line.overrideBatchId() != null;
        if (override) {
            if (!pharmacist) {
                throw new BusinessRuleException("Only a pharmacist can override FEFO batch selection.");
            }
            if (line.overrideReason() == null || line.overrideReason().isBlank()) {
                throw new BusinessRuleException("A reason is required to override FEFO.");
            }
        }
        List<FefoAllocator.Candidate> cands = eligible.stream()
                .map(b -> new FefoAllocator.Candidate(b.getId(), b.getAvailableQuantity().subtract(b.getReservedQuantity()))).toList();
        Long suggested = cands.stream()
                .filter(c -> c.usable().subtract(consumed.getOrDefault(c.batchId(), BigDecimal.ZERO)).signum() > 0)
                .map(FefoAllocator.Candidate::batchId).findFirst().orElse(null);
        List<FefoAllocator.Slice> raw = FefoAllocator.allocate(cands, baseQty, line.overrideBatchId(), consumed);
        Map<Long, MedicineBatch> byId = eligible.stream().collect(Collectors.toMap(MedicineBatch::getId, b -> b));
        List<Slice> slices = new ArrayList<>();
        for (FefoAllocator.Slice s : raw) {
            MedicineBatch b = byId.get(s.batchId());
            BigDecimal price = UnitConversionService.unitPrice(b.getSellingPrice(), factor);
            BigDecimal mrpCap = b.getMrp().multiply(factor).setScale(2, RoundingMode.DOWN);
            if (mrpCap.signum() > 0 && price.compareTo(mrpCap) > 0) {
                price = mrpCap;   // never bill above MRP
            }
            slices.add(new Slice(b, s.baseQuantity(), UnitConversionService.fromBase(factor, s.baseQuantity()), price));
        }
        return new LinePlan(line, med, factor, slices, suggested, override);
    }

    private Prescription checkRestricted(CheckoutRequest req, Map<Long, Medicine> meds, Customer customer,
                                         boolean pharmacist, LocalDate today) {
        List<Medicine> restricted = req.lines().stream().map(l -> meds.get(l.medicineId()))
                .filter(m -> m.getPrescriptionCategory() != null && m.getPrescriptionCategory().isRestricted()).distinct().toList();
        if (restricted.isEmpty()) {
            return null;
        }
        String names = restricted.stream().map(Medicine::getMedicineName).collect(Collectors.joining(", "));
        if (!pharmacist) {
            throw new BusinessRuleException("A pharmacist must complete this bill: it contains restricted drugs (" + names + ").");
        }
        if (req.prescriptionId() == null) {
            throw new BusinessRuleException("Select a verified prescription before billing restricted drugs (" + names + ").");
        }
        Prescription rx = prescriptions.findById(req.prescriptionId())
                .orElseThrow(() -> new BusinessRuleException("Prescription not found."));
        if (!Statuses.VERIFIED.equals(rx.getVerificationStatus()) || rx.getVerifiedBy() == null) {
            throw new BusinessRuleException("Prescription " + rx.getPrescriptionNumber() + " has not been verified.");
        }
        int validDays = Integer.parseInt(settings.get("prescription.validity_days", "180"));
        if (rx.getPrescriptionDate().plusDays(validDays).isBefore(today)) {
            throw new BusinessRuleException("Prescription " + rx.getPrescriptionNumber() + " is older than " + validDays + " days.");
        }
        if (rx.getDoctorName() == null || rx.getDoctorName().isBlank()
                || rx.getDoctorRegistrationNumber() == null || rx.getDoctorRegistrationNumber().isBlank()) {
            throw new BusinessRuleException("The prescription is missing the doctor's name or registration number.");
        }
        for (Medicine m : restricted) {
            if (!prescriptionItems.existsByPrescriptionIdAndMedicineId(rx.getId(), m.getId())) {
                throw new BusinessRuleException(m.getMedicineName() + " is not listed on prescription " + rx.getPrescriptionNumber() + ".");
            }
        }
        patientName(req, customer, rx);
        return rx;
    }

    private static String patientName(CheckoutRequest req, Customer customer, Prescription rx) {
        if (customer != null) { return customer.getCustomerName(); }
        if (rx.getCustomer() != null) { return rx.getCustomer().getCustomerName(); }
        if (req.patientName() != null && !req.patientName().isBlank()) { return req.patientName().trim(); }
        throw new BusinessRuleException("Patient name is required for restricted drugs.");
    }

    /** Payments must cover the total; any excess must be cash change and is not recorded as received. */
    private List<CheckoutRequest.PaymentLine> settlePayments(List<CheckoutRequest.PaymentLine> given, BigDecimal grand) {
        BigDecimal paid = BigDecimal.ZERO;
        long blanks = given.stream().filter(p -> p.amount() == null).count();
        if (blanks > 1) {
            throw new BusinessRuleException("Only one payment line can be left blank to take the balance.");
        }
        if (blanks == 1) {
            BigDecimal others = given.stream().filter(p -> p.amount() != null).map(CheckoutRequest.PaymentLine::amount)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal balance = grand.subtract(others);
            if (balance.signum() <= 0) {
                throw new BusinessRuleException("The other payment lines already cover the total.");
            }
            given = given.stream().map(p -> p.amount() == null
                    ? new CheckoutRequest.PaymentLine(p.method(), balance, p.reference()) : p).toList();
        }
        for (CheckoutRequest.PaymentLine p : given) {
            if (!METHODS.contains(p.method().toUpperCase())) {
                throw new BusinessRuleException("Unsupported payment method " + p.method() + ".");
            }
            paid = paid.add(p.amount());
        }
        int cmp = paid.compareTo(grand);
        if (cmp < 0) {
            throw new BusinessRuleException("Payment is short by " + grand.subtract(paid).toPlainString() + ".");
        }
        List<CheckoutRequest.PaymentLine> out = new ArrayList<>(given);
        if (cmp > 0) {
            BigDecimal excess = paid.subtract(grand);
            for (int i = 0; i < out.size(); i++) {
                CheckoutRequest.PaymentLine p = out.get(i);
                if ("CASH".equalsIgnoreCase(p.method()) && p.amount().compareTo(excess) >= 0) {
                    BigDecimal remaining = p.amount().subtract(excess);
                    if (remaining.signum() == 0) { out.remove(i); }
                    else { out.set(i, new CheckoutRequest.PaymentLine(p.method(), remaining, p.reference())); }
                    return out;
                }
            }
            throw new BusinessRuleException("Overpayment is only accepted as cash change.");
        }
        return out;
    }

    private boolean isInterState(Customer customer) {
        String shop = settings.get(SettingKeys.PHARMACY_STATE_CODE, "");
        return customer != null && customer.getStateCode() != null && !customer.getStateCode().isBlank()
                && !shop.isBlank() && !shop.equals(customer.getStateCode());
    }

    private static CheckoutResult result(Sale s, boolean duplicate) {
        return new CheckoutResult(s.getId(), s.getInvoiceNumber(), s.getGrandTotal(), duplicate);
    }
}
