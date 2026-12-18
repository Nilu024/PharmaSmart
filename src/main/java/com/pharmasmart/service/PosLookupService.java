package com.pharmasmart.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.pharmasmart.dto.PosDtos.*;
import com.pharmasmart.entity.Medicine;
import com.pharmasmart.entity.MedicineBatch;
import com.pharmasmart.exception.BusinessRuleException;
import com.pharmasmart.repository.MedicineBatchRepository;
import com.pharmasmart.repository.MedicineRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Read-only helpers for the billing screen: medicine search with unit prices, and a non-locking FEFO preview. */
@Service
public class PosLookupService {
    private final MedicineRepository medicines;
    private final MedicineBatchRepository batches;
    private final UnitConversionService units;
    private final Clock clock;

    public PosLookupService(MedicineRepository medicines, MedicineBatchRepository batches, UnitConversionService units, Clock businessClock) {
        this.medicines = medicines; this.batches = batches; this.units = units; this.clock = businessClock;
    }

    @Transactional(readOnly = true)
    public List<MedicineLookup> search(String q) {
        String term = q == null ? "" : q.trim();
        if (term.length() < 2) { return List.of(); }
        LocalDate today = LocalDate.now(clock);
        return medicines.searchActive(term, PageRequest.of(0, 15)).stream().map(m -> toLookup(m, today)).toList();
    }

    private MedicineLookup toLookup(Medicine m, LocalDate today) {
        List<MedicineBatch> eligible = batches.findEligible(m.getId(), today);
        BigDecimal stock = batches.usableStock(m.getId(), today);
        BigDecimal base = eligible.isEmpty() ? BigDecimal.ZERO : eligible.get(0).getSellingPrice();
        List<UnitInfo> us = units.unitsOf(m.getId()).stream()
                .map(u -> new UnitInfo(u.getUnitName(), u.getUnitsPerBaseUnit(), UnitConversionService.unitPrice(base, u.getUnitsPerBaseUnit()))).toList();
        return new MedicineLookup(m.getId(), m.getMedicineName(), m.getBrandName(), m.getStrength(), m.getDosageForm(),
                m.getPrescriptionCategory().name(), m.getPrescriptionCategory().isRestricted(), m.getGstRate(), m.getBarcode(), stock, us);
    }

    @Transactional(readOnly = true)
    public FefoPreview preview(Long medicineId, String unit, BigDecimal quantity, Long preferredBatchId) {
        LocalDate today = LocalDate.now(clock);
        List<MedicineBatch> eligible = batches.findEligible(medicineId, today);
        List<BatchInfo> infos = eligible.stream().map(b -> new BatchInfo(b.getId(), b.getBatchNumber(), b.getExpiryDate(),
                b.getAvailableQuantity().subtract(b.getReservedQuantity()), b.getSellingPrice())).toList();
        try {
            BigDecimal base = units.toBase(medicineId, unit, quantity);
            Map<Long, MedicineBatch> byId = new HashMap<>();
            eligible.forEach(b -> byId.put(b.getId(), b));
            List<PreviewSlice> slices = FefoAllocator.allocate(
                    eligible.stream().map(b -> new FefoAllocator.Candidate(b.getId(), b.getAvailableQuantity().subtract(b.getReservedQuantity()))).toList(),
                    base, preferredBatchId, new HashMap<>()).stream()
                    .map(s -> new PreviewSlice(s.batchId(), byId.get(s.batchId()).getBatchNumber(), byId.get(s.batchId()).getExpiryDate(), s.baseQuantity())).toList();
            return new FefoPreview(true, null, slices, infos);
        } catch (BusinessRuleException ex) {
            return new FefoPreview(false, ex.getMessage(), List.of(), infos);
        }
    }
}
