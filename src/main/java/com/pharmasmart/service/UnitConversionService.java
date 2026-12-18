package com.pharmasmart.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

import com.pharmasmart.entity.MedicineUnit;
import com.pharmasmart.exception.BusinessRuleException;
import com.pharmasmart.repository.MedicineUnitRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Converts between selling units (box/strip/tablet) and the base unit in which stock is held. */
@Service
public class UnitConversionService {

    private final MedicineUnitRepository units;

    public UnitConversionService(MedicineUnitRepository units) { this.units = units; }

    @Transactional(readOnly = true)
    public List<MedicineUnit> unitsOf(Long medicineId) {
        return units.findByMedicineIdOrderByUnitsPerBaseUnitAsc(medicineId);
    }

    /** Base units contained in one of the named unit. */
    @Transactional(readOnly = true)
    public BigDecimal factor(Long medicineId, String unitName) {
        return units.findByMedicineIdAndUnitNameIgnoreCase(medicineId, unitName == null ? "" : unitName.trim())
                .map(MedicineUnit::getUnitsPerBaseUnit)
                .orElseThrow(() -> new BusinessRuleException("Unit '" + unitName + "' is not defined for this medicine."));
    }

    @Transactional(readOnly = true)
    public BigDecimal toBase(Long medicineId, String unitName, BigDecimal quantity) {
        return toBase(factor(medicineId, unitName), quantity);
    }

    public static BigDecimal toBase(BigDecimal factor, BigDecimal quantity) {
        if (quantity == null || quantity.signum() <= 0) {
            throw new BusinessRuleException("Quantity must be greater than zero.");
        }
        BigDecimal base = quantity.multiply(factor);
        if (base.setScale(3, RoundingMode.HALF_UP).compareTo(base) != 0) {
            throw new BusinessRuleException("Quantity cannot be expressed in whole base units.");
        }
        return base.setScale(3, RoundingMode.UNNECESSARY);
    }

    /** Quantity in the selected unit for a base quantity (used when one billed line is split across batches). */
    public static BigDecimal fromBase(BigDecimal factor, BigDecimal baseQuantity) {
        return baseQuantity.divide(factor, 3, RoundingMode.HALF_UP);
    }

    /** Per-unit price from a per-base-unit price. */
    public static BigDecimal unitPrice(BigDecimal pricePerBase, BigDecimal factor) {
        return pricePerBase.multiply(factor).setScale(2, RoundingMode.HALF_UP);
    }

    /** Per-base-unit price (4 decimals) from the price of one selected unit. */
    public static BigDecimal pricePerBase(BigDecimal priceOfUnit, BigDecimal factor) {
        return priceOfUnit.divide(factor, 4, RoundingMode.HALF_UP);
    }
}
