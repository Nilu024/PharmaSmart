package com.pharmasmart.service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.pharmasmart.exception.BusinessRuleException;

/**
 * First-Expiry-First-Out allocation over batches that are ALREADY filtered to eligible ones
 * (active, unexpired, with stock) and ordered by expiry then id. Pure logic, no database access, so it
 * is unit-testable; the caller holds the row locks.
 */
public final class FefoAllocator {
    private FefoAllocator() { }

    /** Stock snapshot of a batch. {@code usable} is available minus reserved, in base units. */
    public record Candidate(Long batchId, BigDecimal usable) { }

    public record Slice(Long batchId, BigDecimal baseQuantity) { }

    /**
     * @param preferredBatchId a pharmacist-chosen batch to draw from first (override), or null for pure FEFO
     * @param consumed         stock already taken from each batch by earlier lines of the same sale
     */
    public static List<Slice> allocate(List<Candidate> ordered, BigDecimal needed, Long preferredBatchId,
                                       Map<Long, BigDecimal> consumed) {
        if (needed.signum() <= 0) {
            throw new BusinessRuleException("Quantity must be greater than zero.");
        }
        List<Candidate> sequence = new ArrayList<>(ordered);
        if (preferredBatchId != null) {
            Candidate preferred = sequence.stream().filter(c -> c.batchId().equals(preferredBatchId)).findFirst()
                    .orElseThrow(() -> new BusinessRuleException(
                            "The chosen batch is not eligible (expired, quarantined, recalled or out of stock)."));
            sequence.remove(preferred);
            sequence.add(0, preferred);
        }
        Map<Long, BigDecimal> taken = new LinkedHashMap<>();
        BigDecimal remaining = needed;
        for (Candidate c : sequence) {
            if (remaining.signum() == 0) {
                break;
            }
            BigDecimal free = c.usable().subtract(consumed.getOrDefault(c.batchId(), BigDecimal.ZERO));
            if (free.signum() <= 0) {
                continue;
            }
            BigDecimal take = free.min(remaining);
            taken.merge(c.batchId(), take, BigDecimal::add);
            remaining = remaining.subtract(take);
        }
        if (remaining.signum() > 0) {
            throw new com.pharmasmart.exception.InsufficientStockException("Insufficient stock: short by " + remaining.stripTrailingZeros().toPlainString() + " base units.");
        }
        List<Slice> out = new ArrayList<>();
        taken.forEach((id, qty) -> {
            out.add(new Slice(id, qty));
            consumed.merge(id, qty, BigDecimal::add);
        });
        return out;
    }
}
