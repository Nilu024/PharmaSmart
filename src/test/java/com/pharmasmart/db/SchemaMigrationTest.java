package com.pharmasmart.db;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

import com.pharmasmart.dto.DashboardData;
import com.pharmasmart.service.DashboardService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

/**
 * Boots the application against a real MySQL 8.4 container (requires Docker), lets Flyway run
 * every migration, and checks the guarantees the schema is responsible for. Hibernate runs with
 * ddl-auto=validate, so the context only starts if the schema is consistent.
 */
@SpringBootTest(properties = "pharmasmart.scheduling.enabled=false")
@Testcontainers
class SchemaMigrationTest {

    private static final Set<String> EXPECTED_TABLES = Set.of(
            "users", "roles", "user_roles", "categories", "manufacturers", "medicines", "active_ingredients",
            "medicine_ingredients", "medicine_batches", "stock_movements", "suppliers", "purchase_orders",
            "purchase_order_items", "goods_receipts", "goods_receipt_items", "customers", "sales", "sale_items",
            "payments", "prescriptions", "prescription_items", "restricted_drug_register", "sales_returns",
            "sales_return_items", "purchase_returns", "purchase_return_items", "notifications",
            "reorder_suggestions", "audit_logs", "system_settings", "medicine_units", "fefo_overrides",
            "expiry_actions",
            // technical tables
            "shedlock", "document_sequences");

    @Container
    @ServiceConnection
    static MySQLContainer mysql = new MySQLContainer("mysql:8.4");

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    DashboardService dashboardService;

    @Test
    void createsAllThirtyThreeDomainTablesPlusTechnicalTables() {
        List<String> tables = jdbc.queryForList("""
                SELECT table_name FROM information_schema.tables
                 WHERE table_schema = DATABASE() AND table_type = 'BASE TABLE'
                   AND table_name <> 'flyway_schema_history'
                """, String.class);
        assertThat(tables).containsExactlyInAnyOrderElementsOf(EXPECTED_TABLES);
        assertThat(EXPECTED_TABLES).hasSize(35);
    }

    @Test
    void seedsTheFourRoles() {
        List<String> roles = jdbc.queryForList("SELECT role_name FROM roles", String.class);
        assertThat(roles).containsExactlyInAnyOrder("ADMIN", "PHARMACIST", "CASHIER", "INVENTORY_MANAGER");
    }

    @Test
    void auditLogsAreAppendOnly() {
        jdbc.update("INSERT INTO audit_logs (action, entity_name) VALUES ('TEST', 'schema_test')");
        assertThatThrownBy(() -> jdbc.update("UPDATE audit_logs SET action = 'CHANGED' WHERE entity_name = 'schema_test'"))
                .isInstanceOf(DataAccessException.class).hasMessageContaining("append-only");
        assertThatThrownBy(() -> jdbc.update("DELETE FROM audit_logs WHERE entity_name = 'schema_test'"))
                .isInstanceOf(DataAccessException.class).hasMessageContaining("append-only");
    }

    @Test
    void batchStockCanNeverGoNegative() {
        jdbc.update("INSERT INTO medicines (medicine_name) VALUES ('Check Constraint Test')");
        Long medicineId = jdbc.queryForObject(
                "SELECT id FROM medicines WHERE medicine_name = 'Check Constraint Test'", Long.class);
        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO medicine_batches (medicine_id, batch_number, expiry_date, available_quantity)
                VALUES (?, 'NEG-1', '2030-01-01', -1)
                """, medicineId)).isInstanceOf(DataAccessException.class);
    }

    @Test
    void batchNumberIsUniqueWithinAMedicine() {
        jdbc.update("INSERT INTO medicines (medicine_name) VALUES ('Unique Batch Test')");
        Long medicineId = jdbc.queryForObject(
                "SELECT id FROM medicines WHERE medicine_name = 'Unique Batch Test'", Long.class);
        String insert = "INSERT INTO medicine_batches (medicine_id, batch_number, expiry_date) VALUES (?, 'DUP-1', '2030-01-01')";
        jdbc.update(insert, medicineId);
        assertThatThrownBy(() -> jdbc.update(insert, medicineId)).isInstanceOf(DataAccessException.class);
    }

    @Test
    void dashboardQueriesRunOnTheRealSchema() {
        DashboardData data = dashboardService.getDashboardData();
        assertThat(data.todaySales()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(data.expiryRisk().bands()).hasSize(3);
        assertThat(data.trend().labels()).hasSize(7);
        assertThat(data.recentSales()).isEmpty();
    }
}
