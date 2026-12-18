package com.pharmasmart.dto;

import java.math.BigDecimal;

/** {@code duplicate} is true when the idempotency key had already produced this sale. */
public record CheckoutResult(Long saleId, String invoiceNumber, BigDecimal grandTotal, boolean duplicate) { }
