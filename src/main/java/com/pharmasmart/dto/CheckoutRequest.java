package com.pharmasmart.dto;

import java.math.BigDecimal;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Body of POST /api/sales/checkout. Quantities are in the line's selected unit. */
public record CheckoutRequest(
        @NotBlank @Size(max = 100) String idempotencyKey,
        Long customerId,
        @Size(max = 150) String patientName,
        @Size(max = 2000) String patientAddress,
        Long prescriptionId,
        @NotEmpty @Valid List<Line> lines,
        @NotEmpty @Valid List<PaymentLine> payments) {

    public record Line(
            @NotNull Long medicineId,
            @NotBlank String unit,
            @NotNull @DecimalMin("0.001") BigDecimal quantity,
            @DecimalMin("0") @DecimalMax("100") BigDecimal discountPercent,
            Long overrideBatchId,
            @Size(max = 500) String overrideReason) { }

    public record PaymentLine(
            @NotBlank String method,
            @DecimalMin("0.01") BigDecimal amount,   // null on at most one line = "the balance"
            @Size(max = 100) String reference) { }
}
