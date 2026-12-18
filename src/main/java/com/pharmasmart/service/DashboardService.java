package com.pharmasmart.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Date;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

import com.pharmasmart.dto.DashboardData;
import com.pharmasmart.dto.DashboardData.ExpiringBatch;
import com.pharmasmart.dto.DashboardData.ExpiryBand;
import com.pharmasmart.dto.DashboardData.ExpiryRisk;
import com.pharmasmart.dto.DashboardData.LowStockItem;
import com.pharmasmart.dto.DashboardData.SaleSummary;
import com.pharmasmart.dto.DashboardData.Trend;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Builds the dashboard read model with aggregate SQL. Aggregates are computed
 * in the database rather than by loading entities, which keeps the dashboard
 * fast on large catalogues. Stock is valued at cost: base-unit quantity
 * multiplied by the batch's per-base-unit purchase price.
 */
@Service
public class DashboardService {

	private static final int[][] EXPIRY_WINDOWS = { { 0, 30 }, { 31, 60 }, { 61, 90 } };
	private static final int TREND_DAYS = 7;
	private static final int LIST_LIMIT = 6;
	private static final double MIN_BAND_WEIGHT = 12.0;
	private static final DateTimeFormatter DAY_LABEL = DateTimeFormatter.ofPattern("dd MMM", Locale.ENGLISH);

	private static final String LOW_STOCK_BASE = """
			SELECT m.medicine_name AS medicine_name,
			       COALESCE(SUM(b.available_quantity), 0) AS stock,
			       m.reorder_level AS reorder_level
			  FROM medicines m
			  LEFT JOIN medicine_batches b
			         ON b.medicine_id = m.id AND b.status = 'ACTIVE' AND b.expiry_date >= ?
			 WHERE m.status = 'ACTIVE' AND m.reorder_level > 0
			 GROUP BY m.id, m.medicine_name, m.reorder_level
			HAVING COALESCE(SUM(b.available_quantity), 0) <= m.reorder_level
			""";

	private final JdbcTemplate jdbc;
	private final Clock clock;

	public DashboardService(JdbcTemplate jdbc, Clock businessClock) {
		this.jdbc = jdbc;
		this.clock = businessClock;
	}

	@Transactional(readOnly = true)
	public DashboardData getDashboardData() {
		LocalDate today = LocalDate.now(clock);

		long totalMedicines = queryLong("SELECT COUNT(*) FROM medicines WHERE status = 'ACTIVE'");
		BigDecimal stockValue = queryMoney(
				"SELECT COALESCE(SUM(available_quantity * purchase_price), 0) FROM medicine_batches");

		BigDecimal todaySales = salesBetween(today.atStartOfDay(), today.plusDays(1).atStartOfDay());
		LocalDate monthStart = today.withDayOfMonth(1);
		BigDecimal monthSales = salesBetween(monthStart.atStartOfDay(), today.plusDays(1).atStartOfDay());

		long lowStockCount = queryLong("SELECT COUNT(*) FROM (" + LOW_STOCK_BASE + ") low_stock", today);
		List<LowStockItem> lowStockItems = jdbc.query(
				LOW_STOCK_BASE
						+ " ORDER BY (COALESCE(SUM(b.available_quantity), 0) / m.reorder_level) ASC, m.medicine_name"
						+ " LIMIT " + LIST_LIMIT,
				(rs, i) -> new LowStockItem(rs.getString("medicine_name"), rs.getBigDecimal("stock"),
						rs.getBigDecimal("reorder_level")),
				today);

		return new DashboardData(today, totalMedicines, stockValue, todaySales, monthSales, lowStockCount,
				expiryRisk(today), lowStockItems, expiringBatches(today), recentSales(), trend(today));
	}

	private ExpiryRisk expiryRisk(LocalDate today) {
		List<BigDecimal> values = new ArrayList<>();
		List<Long> counts = new ArrayList<>();
		BigDecimal total = BigDecimal.ZERO;
		long totalBatches = 0;

		for (int[] window : EXPIRY_WINDOWS) {
			jdbc.query("""
					SELECT COALESCE(SUM(available_quantity * purchase_price), 0) AS value, COUNT(*) AS batches
					  FROM medicine_batches
					 WHERE status = 'ACTIVE' AND available_quantity > 0
					   AND expiry_date >= ? AND expiry_date <= ?
					""", rs -> {
				values.add(rs.getBigDecimal("value"));
				counts.add(rs.getLong("batches"));
			}, today.plusDays(window[0]), today.plusDays(window[1]));
		}
		for (int i = 0; i < values.size(); i++) {
			total = total.add(values.get(i));
			totalBatches += counts.get(i);
		}

		List<ExpiryBand> bands = new ArrayList<>();
		for (int i = 0; i < EXPIRY_WINDOWS.length; i++) {
			int from = EXPIRY_WINDOWS[i][0];
			int to = EXPIRY_WINDOWS[i][1];
			String label = from == 0 ? "Next " + to + " days" : from + " to " + to + " days";
			double share = total.signum() == 0 ? 0.0
					: values.get(i).multiply(BigDecimal.valueOf(100)).divide(total, 2, RoundingMode.HALF_UP)
							.doubleValue();
			bands.add(new ExpiryBand(label, from, to, values.get(i), counts.get(i), Math.max(share, MIN_BAND_WEIGHT)));
		}

		BigDecimal[] expiredValue = new BigDecimal[1];
		long[] expiredBatches = new long[1];
		jdbc.query("""
				SELECT COALESCE(SUM(available_quantity * purchase_price), 0) AS value, COUNT(*) AS batches
				  FROM medicine_batches
				 WHERE status IN ('ACTIVE', 'EXPIRED') AND available_quantity > 0 AND expiry_date < ?
				""", rs -> {
			expiredValue[0] = rs.getBigDecimal("value");
			expiredBatches[0] = rs.getLong("batches");
		}, today);

		return new ExpiryRisk(bands, total, totalBatches, expiredValue[0], expiredBatches[0]);
	}

	private List<ExpiringBatch> expiringBatches(LocalDate today) {
		return jdbc.query("""
				SELECT m.medicine_name, b.batch_number, b.expiry_date, b.available_quantity,
				       b.available_quantity * b.purchase_price AS value_at_risk
				  FROM medicine_batches b
				  JOIN medicines m ON m.id = b.medicine_id
				 WHERE b.status = 'ACTIVE' AND b.available_quantity > 0
				   AND b.expiry_date >= ? AND b.expiry_date <= ?
				 ORDER BY b.expiry_date ASC, b.id ASC
				 LIMIT """ + " " + LIST_LIMIT, (rs, i) -> {
			LocalDate expiry = rs.getDate("expiry_date").toLocalDate();
			return new ExpiringBatch(rs.getString("medicine_name"), rs.getString("batch_number"), expiry,
					ChronoUnit.DAYS.between(today, expiry), rs.getBigDecimal("available_quantity"),
					rs.getBigDecimal("value_at_risk"));
		}, today, today.plusDays(90));
	}

	private List<SaleSummary> recentSales() {
		return jdbc.query("""
				SELECT s.invoice_number, c.customer_name, s.sale_date, s.grand_total, s.payment_status
				  FROM sales s
				  LEFT JOIN customers c ON c.id = s.customer_id
				 WHERE s.sale_status = 'COMPLETED'
				 ORDER BY s.sale_date DESC, s.id DESC
				 LIMIT """ + " " + LIST_LIMIT,
				(rs, i) -> new SaleSummary(rs.getString("invoice_number"), rs.getString("customer_name"),
						rs.getTimestamp("sale_date").toLocalDateTime(), rs.getBigDecimal("grand_total"),
						rs.getString("payment_status")));
	}

	private Trend trend(LocalDate today) {
		LocalDate first = today.minusDays(TREND_DAYS - 1L);
		Map<LocalDate, BigDecimal> sales = new TreeMap<>();
		Map<LocalDate, BigDecimal> purchases = new TreeMap<>();

		jdbc.query("""
				SELECT DATE(sale_date) AS day, SUM(grand_total) AS total
				  FROM sales
				 WHERE sale_status = 'COMPLETED' AND sale_date >= ? AND sale_date < ?
				 GROUP BY DATE(sale_date)
				""", rs -> {
			sales.put(rs.getDate("day").toLocalDate(), rs.getBigDecimal("total"));
		}, first.atStartOfDay(), today.plusDays(1).atStartOfDay());

		jdbc.query("""
				SELECT received_date AS day, SUM(total_received_value) AS total
				  FROM goods_receipts
				 WHERE status = 'RECEIVED' AND received_date >= ? AND received_date <= ?
				 GROUP BY received_date
				""", rs -> {
			Date day = rs.getDate("day");
			purchases.put(day.toLocalDate(), rs.getBigDecimal("total"));
		}, first, today);

		List<String> labels = new ArrayList<>();
		List<BigDecimal> salesSeries = new ArrayList<>();
		List<BigDecimal> purchaseSeries = new ArrayList<>();
		for (int i = 0; i < TREND_DAYS; i++) {
			LocalDate day = first.plusDays(i);
			labels.add(day.format(DAY_LABEL));
			salesSeries.add(sales.getOrDefault(day, BigDecimal.ZERO));
			purchaseSeries.add(purchases.getOrDefault(day, BigDecimal.ZERO));
		}
		return new Trend(labels, salesSeries, purchaseSeries);
	}

	private BigDecimal salesBetween(LocalDateTime fromInclusive, LocalDateTime toExclusive) {
		return queryMoney("""
				SELECT COALESCE(SUM(grand_total), 0) FROM sales
				 WHERE sale_status = 'COMPLETED' AND sale_date >= ? AND sale_date < ?
				""", fromInclusive, toExclusive);
	}

	private long queryLong(String sql, Object... args) {
		Long value = jdbc.queryForObject(sql, Long.class, args);
		return value == null ? 0L : value;
	}

	private BigDecimal queryMoney(String sql, Object... args) {
		BigDecimal value = jdbc.queryForObject(sql, BigDecimal.class, args);
		return value == null ? BigDecimal.ZERO : value;
	}
}
