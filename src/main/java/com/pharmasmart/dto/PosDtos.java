package com.pharmasmart.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** JSON shapes returned to the billing screen. */
public final class PosDtos {
    private PosDtos() { }

    public record UnitInfo(String name, BigDecimal factor, BigDecimal price) { }

    public record MedicineLookup(Long id, String name, String brand, String strength, String dosageForm, String schedule,
                                 boolean restricted, BigDecimal gstRate, String barcode, BigDecimal stock, List<UnitInfo> units) { }

    public record BatchInfo(Long id, String batchNumber, LocalDate expiryDate, BigDecimal usable, BigDecimal sellingPricePerBase) { }

    public record PreviewSlice(Long batchId, String batchNumber, LocalDate expiryDate, BigDecimal baseQuantity) { }

    public record FefoPreview(boolean sufficient, String message, List<PreviewSlice> slices, List<BatchInfo> eligibleBatches) { }
}
