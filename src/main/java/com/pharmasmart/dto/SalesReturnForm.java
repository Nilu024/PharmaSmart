package com.pharmasmart.dto;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

public class SalesReturnForm {
    private Long saleId;
    private String reason;
    private List<Row> rows = new ArrayList<>();

    public static class Row {
        private Long saleItemId;
        private BigDecimal quantity;   // in the unit the line was sold in
        private String condition = "GOOD";
        public Long getSaleItemId() { return saleItemId; }
        public void setSaleItemId(Long v) { this.saleItemId = v; }
        public BigDecimal getQuantity() { return quantity; }
        public void setQuantity(BigDecimal v) { this.quantity = v; }
        public String getCondition() { return condition; }
        public void setCondition(String v) { this.condition = v; }
    }

    public Long getSaleId() { return saleId; }
    public void setSaleId(Long v) { this.saleId = v; }
    public String getReason() { return reason; }
    public void setReason(String v) { this.reason = v; }
    public List<Row> getRows() { return rows; }
    public void setRows(List<Row> v) { this.rows = v; }
}
