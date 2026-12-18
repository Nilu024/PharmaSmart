package com.pharmasmart.service;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * GST on tax-inclusive prices (MRP is inclusive of GST in India). Pure functions, no state.
 * Intra-state supplies split tax into CGST + SGST; inter-state supplies charge IGST.
 */
public final class GstCalculator {
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private GstCalculator() { }

    public record Result(BigDecimal taxable, BigDecimal cgst, BigDecimal sgst, BigDecimal igst, BigDecimal net) {
        public BigDecimal totalTax() { return cgst.add(sgst).add(igst); }
    }

    /** @param inclusiveAmount amount payable for the line after discount, tax included */
    public static Result fromInclusive(BigDecimal inclusiveAmount, BigDecimal gstRate, boolean interState) {
        BigDecimal net = inclusiveAmount.setScale(2, RoundingMode.HALF_UP);
        BigDecimal taxable = net.multiply(HUNDRED).divide(HUNDRED.add(gstRate), 2, RoundingMode.HALF_UP);
        BigDecimal tax = net.subtract(taxable);
        if (interState) {
            return new Result(taxable, BigDecimal.ZERO.setScale(2), BigDecimal.ZERO.setScale(2), tax, net);
        }
        BigDecimal cgst = tax.divide(BigDecimal.valueOf(2), 2, RoundingMode.HALF_UP);
        return new Result(taxable, cgst, tax.subtract(cgst), BigDecimal.ZERO.setScale(2), net);
    }

    /** Discount of a percentage on a gross amount, rounded to paise. */
    public static BigDecimal percentOf(BigDecimal amount, BigDecimal percent) {
        return amount.multiply(percent).divide(HUNDRED, 2, RoundingMode.HALF_UP);
    }
}
