package com.pharmasmart.dto;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

public class PurchaseReturnForm {
    private Long supplierId;
    private String reason;
    private List<Row> rows = new ArrayList<>();

    public static class Row {
        private Long batchId;
        private String unit = "STRIP";
        private BigDecimal quantity;
        public Long getBatchId() { return batchId; }
        public void setBatchId(Long v) { this.batchId = v; }
        public String getUnit() { return unit; }
        public void setUnit(String v) { this.unit = v; }
        public BigDecimal getQuantity() { return quantity; }
        public void setQuantity(BigDecimal v) { this.quantity = v; }
    }

    public Long getSupplierId() { return supplierId; }
    public void setSupplierId(Long v) { this.supplierId = v; }
    public String getReason() { return reason; }
    public void setReason(String v) { this.reason = v; }
    public List<Row> getRows() { return rows; }
    public void setRows(List<Row> v) { this.rows = v; }
}
