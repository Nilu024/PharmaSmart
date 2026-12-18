package com.pharmasmart.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import com.pharmasmart.entity.Medicine;
import com.pharmasmart.entity.MedicineBatch;
import com.pharmasmart.entity.MedicineIngredient;
import com.pharmasmart.exception.ResourceNotFoundException;
import com.pharmasmart.repository.MedicineBatchRepository;
import com.pharmasmart.repository.MedicineIngredientRepository;
import com.pharmasmart.repository.MedicineRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Finds in-stock medicines with the same set of active ingredients. Results are SUGGESTIONS for the
 * pharmacist: nothing is substituted automatically, and the substitution rules must be checked before release.
 * Prices are compared per base unit and scaled to the source medicine's pack size.
 */
@Service
public class AlternativesService {
    private final MedicineRepository medicines;
    private final MedicineIngredientRepository ingredients;
	private final MedicineBatchRepository batches;
    private final Clock clock;

    public AlternativesService(MedicineRepository medicines, MedicineIngredientRepository ingredients, MedicineBatchRepository batches, Clock businessClock) {
        this.medicines = medicines; this.ingredients = ingredients; this.batches = batches; this.clock = businessClock;
    }

    public record Alternative(Medicine medicine, boolean sameStrength, boolean sameForm, BigDecimal pricePerBase, BigDecimal marginPerBase,
                              BigDecimal marginPercent, BigDecimal savingPerPack, BigDecimal stock) { }

    public record Result(Medicine source, BigDecimal sourcePricePerBase, int packSize, List<Alternative> equivalents, List<Alternative> related) { }

    @Transactional(readOnly = true)
    public Result find(Long medicineId) {
        Medicine src = medicines.findById(medicineId).orElseThrow(() -> new ResourceNotFoundException("Medicine not found"));
        LocalDate today = LocalDate.now(clock);
        Map<Long, List<MedicineIngredient>> byMedicine = ingredients.findAllWithRefs().stream().collect(Collectors.groupingBy(i -> i.getMedicine().getId()));
        List<MedicineIngredient> srcIng = byMedicine.getOrDefault(medicineId, List.of());
        Set<Long> srcSet = srcIng.stream().map(i -> i.getIngredient().getId()).collect(Collectors.toSet());
        BigDecimal srcPrice = priceOf(medicineId, today);
        int pack = src.getPackSize() == null || src.getPackSize() < 1 ? 10 : src.getPackSize();
        List<Alternative> eq = new ArrayList<>(), rel = new ArrayList<>();
        if (!srcSet.isEmpty()) {
            for (Map.Entry<Long, List<MedicineIngredient>> e : byMedicine.entrySet()) {
                if (e.getKey().equals(medicineId)) { continue; }
                Set<Long> set = e.getValue().stream().map(i -> i.getIngredient().getId()).collect(Collectors.toSet());
                if (!set.equals(srcSet)) { continue; }
                Medicine alt = e.getValue().get(0).getMedicine();
                if (!"ACTIVE".equals(alt.getStatus())) { continue; }
                BigDecimal stock = batches.usableStock(alt.getId(), today);
                if (stock.signum() <= 0) { continue; }
                List<MedicineBatch> eligible = batches.findEligible(alt.getId(), today);
                MedicineBatch first = eligible.get(0);
                BigDecimal price = first.getSellingPrice();
                BigDecimal margin = price.subtract(first.getPurchasePrice());
                BigDecimal pct = price.signum() == 0 ? BigDecimal.ZERO : margin.multiply(BigDecimal.valueOf(100)).divide(price, 1, RoundingMode.HALF_UP);
                BigDecimal saving = srcPrice == null ? BigDecimal.ZERO : srcPrice.subtract(price).multiply(BigDecimal.valueOf(pack)).setScale(2, RoundingMode.HALF_UP);
                boolean strength = sameStrengths(srcIng, e.getValue());
                boolean form = Objects.equals(norm(src.getDosageForm()), norm(alt.getDosageForm()));
                Alternative a = new Alternative(alt, strength, form, price, margin, pct, saving, stock);
                (strength && form ? eq : rel).add(a);
            }
        }
        Comparator<Alternative> bySaving = Comparator.comparing(Alternative::savingPerPack).reversed();
        eq.sort(bySaving);
        rel.sort(bySaving);
        return new Result(src, srcPrice, pack, eq, rel);
    }

    private BigDecimal priceOf(Long medicineId, LocalDate today) {
        List<MedicineBatch> eligible = batches.findEligible(medicineId, today);
        return eligible.isEmpty() ? null : eligible.get(0).getSellingPrice();
    }

    private static boolean sameStrengths(List<MedicineIngredient> a, List<MedicineIngredient> b) {
        Map<Long, String> ma = new HashMap<>(), mb = new HashMap<>();
        a.forEach(i -> ma.put(i.getIngredient().getId(), key(i)));
        b.forEach(i -> mb.put(i.getIngredient().getId(), key(i)));
        return ma.equals(mb);
    }

    private static String key(MedicineIngredient i) {
        return (i.getStrengthValue() == null ? "" : i.getStrengthValue().stripTrailingZeros().toPlainString()) + "|" + norm(i.getStrengthUnit());
    }

    private static String norm(String s) { return s == null ? "" : s.trim().toLowerCase(); }
}
