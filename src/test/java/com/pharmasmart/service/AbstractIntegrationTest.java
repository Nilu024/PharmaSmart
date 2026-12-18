package com.pharmasmart.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.mysql.MySQLContainer;

/**
 * Real MySQL 8.4 (Testcontainers, needs Docker) shared by the integration tests
 * of one JVM. Every test seeds its own uniquely named medicines, so tests do
 * not depend on each other.
 */
@SpringBootTest(properties = { "pharmasmart.scheduling.enabled=false" })
public abstract class AbstractIntegrationTest {

	static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.4");
	static {
		MYSQL.start();
	}

	@DynamicPropertySource
	static void database(DynamicPropertyRegistry r) {
		r.add("spring.datasource.url", MYSQL::getJdbcUrl);
		r.add("spring.datasource.username", MYSQL::getUsername);
		r.add("spring.datasource.password", MYSQL::getPassword);
	}

	@Autowired
	protected JdbcTemplate jdbc;

	protected long seedUser(String role) {
		String email = UUID.randomUUID() + "@test.in";
		jdbc.update("INSERT INTO users (full_name, email, password, status) VALUES (?, ?, 'x', 'ACTIVE')",
				role + " tester", email);
		Long id = jdbc.queryForObject("SELECT id FROM users WHERE email = ?", Long.class, email);
		jdbc.update("INSERT INTO user_roles (user_id, role_id) SELECT ?, id FROM roles WHERE role_name = ?", id, role);
		return id;
	}

	/** A medicine sold as TABLET (base), STRIP (10) and BOX (100). */
	protected long medicine(String schedule) {
		String name = "Test med " + UUID.randomUUID();
		jdbc.update(
				"INSERT INTO medicines (medicine_name, prescription_category, gst_rate, status) VALUES (?, ?, 12, 'ACTIVE')",
				name, schedule);
		Long id = jdbc.queryForObject("SELECT id FROM medicines WHERE medicine_name = ?", Long.class, name);
		jdbc.update(
				"INSERT INTO medicine_units (medicine_id, unit_name, units_per_base_unit, is_base_unit) VALUES (?, 'TABLET', 1, 1), (?, 'STRIP', 10, 0), (?, 'BOX', 100, 0)",
				id, id, id);
		return id;
	}

	protected long batch(long medicineId, String number, int expiryInDays, String qty, String status) {
		jdbc.update(
				"""
						INSERT INTO medicine_batches (medicine_id, batch_number, expiry_date, purchase_price, mrp, selling_price, available_quantity, status)
						VALUES (?, ?, ?, 1.0000, 1.2000, 1.2000, ?, ?)
						""",
				medicineId, number, LocalDate.now().plusDays(expiryInDays), new BigDecimal(qty), status);
		return jdbc.queryForObject("SELECT id FROM medicine_batches WHERE medicine_id = ? AND batch_number = ?",
				Long.class, medicineId, number);
	}

	protected BigDecimal stock(long batchId) {
		return jdbc.queryForObject("SELECT available_quantity FROM medicine_batches WHERE id = ?", BigDecimal.class,
				batchId);
	}

	protected long prescription(long medicineId, String status, long verifier) {
		String no = "RX-" + UUID.randomUUID();
		jdbc.update(
				"INSERT INTO prescriptions (prescription_number, doctor_name, doctor_registration_number, prescription_date, verification_status, verified_by) VALUES (?, 'Dr Test', 'MMC123', ?, ?, ?)",
				no, LocalDate.now(), status, "VERIFIED".equals(status) ? verifier : null);
		Long id = jdbc.queryForObject("SELECT id FROM prescriptions WHERE prescription_number = ?", Long.class, no);
		jdbc.update(
				"INSERT INTO prescription_items (prescription_id, medicine_id, prescribed_quantity) VALUES (?, ?, 100)",
				id, medicineId);
		return id;
	}
}