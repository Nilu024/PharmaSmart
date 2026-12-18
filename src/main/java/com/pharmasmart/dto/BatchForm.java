package com.pharmasmart.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.format.annotation.DateTimeFormat;

public class BatchForm {
    @NotNull(message = "Select a medicine") private Long medicineId;
    @NotBlank(message = "Batch number is required") @Size(max = 100) private String batchNumber;
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) private LocalDate manufacturingDate;
    @NotNull(message = "Expiry date is required") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) private LocalDate expiryDate;
    @NotBlank(message = "Unit is required") private String unit = "STRIP";
    @NotNull @DecimalMin(value = "0.001", message = "Quantity must be positive") private BigDecimal quantity;
    @NotNull @DecimalMin("0") private BigDecimal purchasePrice;
    @NotNull @DecimalMin("0") private BigDecimal mrp;
    @DecimalMin("0") private BigDecimal sellingPrice;

    public Long getMedicineId() { return medicineId; }
    public void setMedicineId(Long v) { this.medicineId = v; }
    public String getBatchNumber() { return batchNumber; }
    public void setBatchNumber(String v) { this.batchNumber = v; }
    public LocalDate getManufacturingDate() { return manufacturingDate; }
    public void setManufacturingDate(LocalDate v) { this.manufacturingDate = v; }
    public LocalDate getExpiryDate() { return expiryDate; }
    public void setExpiryDate(LocalDate v) { this.expiryDate = v; }
    public String getUnit() { return unit; }
    public void setUnit(String v) { this.unit = v; }
    public BigDecimal getQuantity() { return quantity; }
    public void setQuantity(BigDecimal v) { this.quantity = v; }
    public BigDecimal getPurchasePrice() { return purchasePrice; }
    public void setPurchasePrice(BigDecimal v) { this.purchasePrice = v; }
    public BigDecimal getMrp() { return mrp; }
    public void setMrp(BigDecimal v) { this.mrp = v; }
    public BigDecimal getSellingPrice() { return sellingPrice; }
    public void setSellingPrice(BigDecimal v) { this.sellingPrice = v; }
}
