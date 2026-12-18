package com.pharmasmart.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import jakarta.validation.constraints.NotNull;
import org.springframework.format.annotation.DateTimeFormat;

public class PurchaseOrderForm {
    @NotNull(message = "Select a supplier") private Long supplierId;
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) private LocalDate expectedDeliveryDate;
    private List<ItemRow> items = new ArrayList<>();

    public static class ItemRow {
        private Long medicineId;
        private String unit = "STRIP";
        private BigDecimal quantity;
        private BigDecimal unitPrice;
        private BigDecimal expectedMrp;
        private BigDecimal taxRate;
        public Long getMedicineId() { return medicineId; }
        public void setMedicineId(Long v) { this.medicineId = v; }
        public String getUnit() { return unit; }
        public void setUnit(String v) { this.unit = v; }
        public BigDecimal getQuantity() { return quantity; }
        public void setQuantity(BigDecimal v) { this.quantity = v; }
        public BigDecimal getUnitPrice() { return unitPrice; }
        public void setUnitPrice(BigDecimal v) { this.unitPrice = v; }
        public BigDecimal getExpectedMrp() { return expectedMrp; }
        public void setExpectedMrp(BigDecimal v) { this.expectedMrp = v; }
        public BigDecimal getTaxRate() { return taxRate; }
        public void setTaxRate(BigDecimal v) { this.taxRate = v; }
    }

    public Long getSupplierId() { return supplierId; }
    public void setSupplierId(Long v) { this.supplierId = v; }
    public LocalDate getExpectedDeliveryDate() { return expectedDeliveryDate; }
    public void setExpectedDeliveryDate(LocalDate v) { this.expectedDeliveryDate = v; }
    public List<ItemRow> getItems() { return items; }
    public void setItems(List<ItemRow> v) { this.items = v; }
}
