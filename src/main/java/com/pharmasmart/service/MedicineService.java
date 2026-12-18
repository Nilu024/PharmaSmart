package com.pharmasmart.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import com.pharmasmart.constants.Statuses;
import com.pharmasmart.dto.MedicineForm;
import com.pharmasmart.entity.*;
import com.pharmasmart.exception.BusinessRuleException;
import com.pharmasmart.exception.ResourceNotFoundException;
import com.pharmasmart.repository.*;
import com.pharmasmart.util.Strings;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MedicineService {
    private final MedicineRepository medicines;
    private final MedicineUnitRepository unitRepo;
    private final MedicineIngredientRepository ingredientRepo;
    private final CategoryRepository categories;
    private final ManufacturerRepository manufacturers;
    private final ActiveIngredientRepository ingredients;
    private final MedicineBatchRepository batches;
    private final AuditService audit;
    private final Clock clock;

    public MedicineService(MedicineRepository medicines, MedicineUnitRepository unitRepo, MedicineIngredientRepository ingredientRepo,
                           CategoryRepository categories, ManufacturerRepository manufacturers, ActiveIngredientRepository ingredients,
                           MedicineBatchRepository batches, AuditService audit, Clock businessClock) {
        this.medicines = medicines; this.unitRepo = unitRepo; this.ingredientRepo = ingredientRepo; this.categories = categories;
        this.manufacturers = manufacturers; this.ingredients = ingredients; this.batches = batches; this.audit = audit; this.clock = businessClock;
    }

    public record Row(Medicine medicine, BigDecimal usableStock) { }

    @Transactional(readOnly = true)
    public Page<Row> search(String q, int page) {
        LocalDate today = LocalDate.now(clock);
        return medicines.search(q == null ? "" : q.trim(), PageRequest.of(Math.max(page, 0), 15, Sort.by("medicineName")))
                .map(m -> new Row(m, batches.usableStock(m.getId(), today)));
    }

    @Transactional(readOnly = true)
    public Medicine get(Long id) {
        return medicines.findById(id).orElseThrow(() -> new ResourceNotFoundException("Medicine " + id + " not found"));
    }

    @Transactional(readOnly = true)
    public MedicineForm toForm(Long id) {
        Medicine m = get(id);
        MedicineForm f = new MedicineForm();
        f.setId(m.getId()); f.setMedicineName(m.getMedicineName()); f.setBrandName(m.getBrandName());
        f.setCategoryId(m.getCategory() == null ? null : m.getCategory().getId());
        f.setManufacturerId(m.getManufacturer() == null ? null : m.getManufacturer().getId());
        f.setDosageForm(m.getDosageForm()); f.setStrength(m.getStrength()); f.setPrescriptionCategory(m.getPrescriptionCategory());
        f.setHsnCode(m.getHsnCode()); f.setGstRate(m.getGstRate()); f.setPackSize(m.getPackSize());
        f.setReorderLevel(m.getReorderLevel()); f.setBarcode(m.getBarcode());
        for (MedicineUnit u : unitRepo.findByMedicineIdOrderByUnitsPerBaseUnitAsc(id)) {
            MedicineForm.UnitRow r = new MedicineForm.UnitRow();
            r.setUnitName(u.getUnitName()); r.setUnitsPerBaseUnit(u.getUnitsPerBaseUnit());
            f.getUnits().add(r);
        }
        for (MedicineIngredient i : ingredientRepo.findByMedicine(id)) {
            MedicineForm.IngredientRow r = new MedicineForm.IngredientRow();
            r.setIngredientId(i.getIngredient().getId()); r.setStrengthValue(i.getStrengthValue()); r.setStrengthUnit(i.getStrengthUnit());
            f.getIngredients().add(r);
        }
        return f;
    }

    /** Default unit rows for a new medicine; the user edits the factors. */
    public static MedicineForm blankForm() {
        MedicineForm f = new MedicineForm();
        String[][] defaults = {{"TABLET", "1"}, {"STRIP", "10"}, {"BOX", "100"}};
        for (String[] d : defaults) {
            MedicineForm.UnitRow r = new MedicineForm.UnitRow();
            r.setUnitName(d[0]); r.setUnitsPerBaseUnit(new BigDecimal(d[1]));
            f.getUnits().add(r);
        }
        f.getIngredients().add(new MedicineForm.IngredientRow());
        return f;
    }

    @Transactional
    public Medicine save(MedicineForm f) {
        List<MedicineForm.UnitRow> unitRows = f.getUnits().stream()
                .filter(r -> r.getUnitName() != null && !r.getUnitName().isBlank()).toList();
        if (unitRows.isEmpty()) { throw new BusinessRuleException("Define at least one unit, with the smallest unit having a factor of 1."); }
        long bases = unitRows.stream().filter(r -> r.getUnitsPerBaseUnit() != null && r.getUnitsPerBaseUnit().compareTo(BigDecimal.ONE) == 0).count();
        if (bases != 1) { throw new BusinessRuleException("Exactly one unit must have a factor of 1: that is the base unit in which stock is held."); }
        if (unitRows.stream().anyMatch(r -> r.getUnitsPerBaseUnit() == null || r.getUnitsPerBaseUnit().signum() <= 0)) {
            throw new BusinessRuleException("Every unit needs a factor greater than zero.");
        }
        if (unitRows.stream().map(r -> r.getUnitName().trim().toUpperCase()).distinct().count() != unitRows.size()) {
            throw new BusinessRuleException("Unit names must be unique.");
        }
        String barcode = Strings.blankToNull(f.getBarcode());
        if (barcode != null) {
            medicines.findByBarcode(barcode).filter(o -> !Objects.equals(o.getId(), f.getId()))
                    .ifPresent(o -> { throw new BusinessRuleException("Barcode already belongs to " + o.getMedicineName() + "."); });
        }
        boolean create = f.getId() == null;
        Medicine m = create ? new Medicine() : get(f.getId());
        Map<String, Object> before = create ? null : snapshot(m);
        m.setMedicineName(f.getMedicineName().trim());
        m.setBrandName(Strings.blankToNull(f.getBrandName()));
        m.setCategory(f.getCategoryId() == null ? null : categories.getReferenceById(f.getCategoryId()));
        m.setManufacturer(f.getManufacturerId() == null ? null : manufacturers.getReferenceById(f.getManufacturerId()));
        m.setDosageForm(Strings.blankToNull(f.getDosageForm()));
        m.setStrength(Strings.blankToNull(f.getStrength()));
        m.setPrescriptionCategory(f.getPrescriptionCategory());
        m.setHsnCode(Strings.blankToNull(f.getHsnCode()));
        m.setGstRate(f.getGstRate());
        m.setPackSize(f.getPackSize());
        m.setReorderLevel(f.getReorderLevel());
        m.setBarcode(barcode);
        if (create) { m.setStatus(Statuses.ACTIVE); }
        m = medicines.save(m);

        unitRepo.deleteByMedicine(m.getId());
        ingredientRepo.deleteByMedicine(m.getId());
        unitRepo.flush();
        for (MedicineForm.UnitRow r : unitRows) {
            MedicineUnit u = new MedicineUnit();
            u.setMedicine(m); u.setUnitName(r.getUnitName().trim().toUpperCase()); u.setUnitsPerBaseUnit(r.getUnitsPerBaseUnit());
            u.setBaseUnit(r.getUnitsPerBaseUnit().compareTo(BigDecimal.ONE) == 0);
            unitRepo.save(u);
        }
        for (MedicineForm.IngredientRow r : f.getIngredients()) {
            if (r.getIngredientId() == null) { continue; }
            MedicineIngredient i = new MedicineIngredient();
            i.setMedicine(m); i.setIngredient(ingredients.getReferenceById(r.getIngredientId()));
            i.setStrengthValue(r.getStrengthValue()); i.setStrengthUnit(Strings.blankToNull(r.getStrengthUnit()));
            ingredientRepo.save(i);
        }
        Map<String, Object> after = snapshot(m);
        audit.log(create ? "MEDICINE_CREATED" : "MEDICINE_UPDATED", "Medicine", m.getId(), before, after);
        if (!create && before != null && !Objects.equals(before.get("gstRate"), after.get("gstRate"))) {
            audit.log("PRICE_CHANGE", "Medicine", m.getId(), Map.of("gstRate", before.get("gstRate")), Map.of("gstRate", after.get("gstRate")));
        }
        return m;
    }

    @Transactional
    public void toggleStatus(Long id) {
        Medicine m = get(id);
        String old = m.getStatus();
        m.setStatus(Statuses.ACTIVE.equals(old) ? Statuses.INACTIVE : Statuses.ACTIVE);
        audit.log("MEDICINE_STATUS_CHANGED", "Medicine", id, Map.of("status", old), Map.of("status", m.getStatus()));
    }

    @Transactional(readOnly = true)
    public List<Category> activeCategories() { return categories.findByStatusOrderByCategoryName(Statuses.ACTIVE); }

    @Transactional(readOnly = true)
    public List<Manufacturer> allManufacturers() { return manufacturers.findAllByOrderByManufacturerName(); }

    @Transactional(readOnly = true)
    public List<ActiveIngredient> allIngredients() { return ingredients.findAllByOrderByIngredientName(); }

    private static Map<String, Object> snapshot(Medicine m) {
        Map<String, Object> s = new LinkedHashMap<>();
        s.put("name", m.getMedicineName()); s.put("schedule", m.getPrescriptionCategory() == null ? null : m.getPrescriptionCategory().name());
        s.put("gstRate", m.getGstRate()); s.put("hsn", m.getHsnCode()); s.put("reorderLevel", m.getReorderLevel()); s.put("status", m.getStatus());
        return s;
    }
}
