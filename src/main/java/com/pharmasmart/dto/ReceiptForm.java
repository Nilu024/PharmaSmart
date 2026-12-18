package com.pharmasmart.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.springframework.format.annotation.DateTimeFormat;

/** Goods receipt: quantities and prices are in each purchase-order line's own unit. */
public class ReceiptForm {
    private String supplierInvoiceNumber;
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) private LocalDate receivedDate;
    private List<Row> rows = new ArrayList<>();

    public static class Row {
        private Long poItemId;
        private String batchNumber;
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) private LocalDate manufacturingDate;
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) private LocalDate expiryDate;
        private BigDecimal receivedQuantity;
        private BigDecimal acceptedQuantity;
        private BigDecimal unitPrice;
        private BigDecimal mrp;
        public Long getPoItemId() { return poItemId; }
        public void setPoItemId(Long v) { this.poItemId = v; }
        public String getBatchNumber() { return batchNumber; }
        public void setBatchNumber(String v) { this.batchNumber = v; }
        public LocalDate getManufacturingDate() { return manufacturingDate; }
        public void setManufacturingDate(LocalDate v) { this.manufacturingDate = v; }
        public LocalDate getExpiryDate() { return expiryDate; }
        public void setExpiryDate(LocalDate v) { this.expiryDate = v; }
        public BigDecimal getReceivedQuantity() { return receivedQuantity; }
        public void setReceivedQuantity(BigDecimal v) { this.receivedQuantity = v; }
        public BigDecimal getAcceptedQuantity() { return acceptedQuantity; }
        public void setAcceptedQuantity(BigDecimal v) { this.acceptedQuantity = v; }
        public BigDecimal getUnitPrice() { return unitPrice; }
        public void setUnitPrice(BigDecimal v) { this.unitPrice = v; }
        public BigDecimal getMrp() { return mrp; }
        public void setMrp(BigDecimal v) { this.mrp = v; }
    }

    public String getSupplierInvoiceNumber() { return supplierInvoiceNumber; }
    public void setSupplierInvoiceNumber(String v) { this.supplierInvoiceNumber = v; }
    public LocalDate getReceivedDate() { return receivedDate; }
    public void setReceivedDate(LocalDate v) { this.receivedDate = v; }
    public List<Row> getRows() { return rows; }
    public void setRows(List<Row> v) { this.rows = v; }
}
