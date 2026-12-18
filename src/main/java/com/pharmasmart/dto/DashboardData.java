package com.pharmasmart.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Read model for the dashboard page. Nested records keep the dashboard's shapes together.
 * Templates call accessors as methods, e.g. {@code ${dashboardData.todaySales()}}.
 */
public record DashboardData(
        LocalDate today,
        long totalMedicines,
        BigDecimal stockValue,
        BigDecimal todaySales,
        BigDecimal monthSales,
        long lowStockCount,
        ExpiryRisk expiryRisk,
        List<LowStockItem> lowStockItems,
        List<ExpiringBatch> expiringBatches,
        List<SaleSummary> recentSales,
        Trend trend) {

    /** One disjoint expiry window, e.g. days 31 to 60 from today. */
    public record ExpiryBand(String label, int fromDay, int toDay, BigDecimal value, long batches, double weight) {
    }

    /**
     * Stock value at risk, split into three disjoint windows (0-30, 31-60, 61-90 days),
     * plus stock that is already past expiry but still on the shelf.
     */
    public record ExpiryRisk(List<ExpiryBand> bands, BigDecimal totalWithin90, long batchesWithin90,
                             BigDecimal expiredValue, long expiredBatches) {
        public boolean hasRisk() {
            return totalWithin90.signum() > 0;
        }
    }

    public record LowStockItem(String medicineName, BigDecimal currentStock, BigDecimal reorderLevel) {
    }

    public record ExpiringBatch(String medicineName, String batchNumber, LocalDate expiryDate, long daysLeft,
                                BigDecimal availableQuantity, BigDecimal valueAtRisk) {
    }

    public record SaleSummary(String invoiceNumber, String customerName, LocalDateTime saleDate,
                              BigDecimal grandTotal, String paymentStatus) {
    }

    /** Seven-day sales and purchase series for the dashboard chart. */
    public record Trend(List<String> labels, List<BigDecimal> sales, List<BigDecimal> purchases) {

        /** Chart data is handed to JavaScript through data attributes as delimited strings. */
        public String labelsJoined() {
            return String.join("|", labels);
        }

        public String salesJoined() {
            return join(sales);
        }

        public String purchasesJoined() {
            return join(purchases);
        }

        public boolean hasData() {
            return sales.stream().anyMatch(v -> v.signum() > 0)
                    || purchases.stream().anyMatch(v -> v.signum() > 0);
        }

        private static String join(List<BigDecimal> values) {
            return values.stream().map(BigDecimal::toPlainString).reduce((a, b) -> a + "," + b).orElse("");
        }
    }
}
