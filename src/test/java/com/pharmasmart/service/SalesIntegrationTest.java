package com.pharmasmart.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import com.pharmasmart.dto.CheckoutRequest;
import com.pharmasmart.dto.CheckoutResult;
import com.pharmasmart.exception.BusinessRuleException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** The engineering proof points: oversell, idempotency, FEFO split and unit conversion, on a real MySQL. */
class SalesIntegrationTest extends AbstractIntegrationTest {

    @Autowired SalesCheckoutFacade checkout;

    private static CheckoutRequest cash(String key, Long rx, CheckoutRequest.Line... lines) {
        return new CheckoutRequest(key, null, "Patient One", null, rx, List.of(lines), List.of(new CheckoutRequest.PaymentLine("CASH", null, null)));
    }

    private static CheckoutRequest.Line line(long medicineId, String unit, String qty) {
        return new CheckoutRequest.Line(medicineId, unit, new BigDecimal(qty), BigDecimal.ZERO, null, null);
    }

    @Test
    void concurrentSalesNeverOversellOneBatch() throws Exception {
        long cashier = seedUser("CASHIER");
        long med = medicine("OTC");
        long batch = batch(med, "CONC-1", 200, "100", "ACTIVE");
        int threads = 20;                                      // each buys 1 strip (10 units): only 10 can succeed
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch go = new CountDownLatch(1);
        List<Future<Boolean>> results = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            Callable<Boolean> task = () -> {
                go.await();
                try { checkout.checkout(cash(UUID.randomUUID().toString(), null, line(med, "STRIP", "1")), cashier); return true; }
                catch (BusinessRuleException e) { return false; }
            };
            results.add(pool.submit(task));
        }
        go.countDown();
        long ok = 0;
        for (Future<Boolean> f : results) { if (f.get()) { ok++; } }
        pool.shutdown();
        assertThat(ok).isEqualTo(10);
        assertThat(stock(batch)).isEqualByComparingTo("0");
        BigDecimal sold = jdbc.queryForObject("SELECT COALESCE(SUM(base_quantity),0) FROM sale_items WHERE batch_id = ?", BigDecimal.class, batch);
        assertThat(sold).isEqualByComparingTo("100");
        BigDecimal ledger = jdbc.queryForObject("SELECT COALESCE(SUM(quantity),0) FROM stock_movements WHERE batch_id = ? AND movement_type = 'SALE'", BigDecimal.class, batch);
        assertThat(ledger).isEqualByComparingTo("-100");
    }

    @Test
    void repeatedSubmitsOfTheSameKeyCreateExactlyOneSale() throws Exception {
        long cashier = seedUser("CASHIER");
        long med = medicine("OTC");
        long batch = batch(med, "IDEM-1", 200, "100", "ACTIVE");
        String key = "idem-" + UUID.randomUUID();
        ExecutorService pool = Executors.newFixedThreadPool(8);
        List<Future<CheckoutResult>> fs = new ArrayList<>();
        for (int i = 0; i < 8; i++) { fs.add(pool.submit(() -> checkout.checkout(cash(key, null, line(med, "STRIP", "2")), cashier))); }
        long firstId = fs.get(0).get().saleId();
        for (Future<CheckoutResult> f : fs) { assertThat(f.get().saleId()).isEqualTo(firstId); }
        pool.shutdown();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sales WHERE idempotency_key = ?", Long.class, key)).isEqualTo(1L);
        assertThat(stock(batch)).isEqualByComparingTo("80");   // deducted once
    }

    @Test
    void oneLineIsSplitAcrossBatchesSkippingExpiredQuarantinedAndRecalledStock() {
        long cashier = seedUser("CASHIER");
        long med = medicine("OTC");
        long expired = batch(med, "EXP", -5, "50", "ACTIVE");
        long quarantined = batch(med, "QUAR", 5, "100", "QUARANTINED");
        long recalled = batch(med, "REC", 6, "100", "RECALLED");
        long first = batch(med, "FIRST", 10, "15", "ACTIVE");
        long second = batch(med, "SECOND", 40, "100", "ACTIVE");
        checkout.checkout(cash("fefo-" + UUID.randomUUID(), null, line(med, "TABLET", "25")), cashier);
        assertThat(stock(first)).isEqualByComparingTo("0");
        assertThat(stock(second)).isEqualByComparingTo("90");
        assertThat(stock(expired)).isEqualByComparingTo("50");
        assertThat(stock(quarantined)).isEqualByComparingTo("100");
        assertThat(stock(recalled)).isEqualByComparingTo("100");
    }

    @Test
    void boxStripAndTabletSalesLeaveAConsistentStockCount() {
        long cashier = seedUser("CASHIER");
        long med = medicine("OTC");
        long batch = batch(med, "UNITS-1", 300, "500", "ACTIVE");
        checkout.checkout(cash("u1-" + UUID.randomUUID(), null, line(med, "BOX", "1")), cashier);       // 100
        checkout.checkout(cash("u2-" + UUID.randomUUID(), null, line(med, "STRIP", "2")), cashier);     // 20
        checkout.checkout(cash("u3-" + UUID.randomUUID(), null, line(med, "TABLET", "5")), cashier);    // 5
        assertThat(stock(batch)).isEqualByComparingTo("375");
        BigDecimal sold = jdbc.queryForObject("SELECT SUM(base_quantity) FROM sale_items WHERE batch_id = ?", BigDecimal.class, batch);
        assertThat(sold).isEqualByComparingTo("125");
    }

    @Test
    void failedSaleRollsBackEveryChange() {
        long cashier = seedUser("CASHIER");
        long okMed = medicine("OTC");
        long shortMed = medicine("OTC");
        long okBatch = batch(okMed, "RB-OK", 100, "50", "ACTIVE");
        batch(shortMed, "RB-SHORT", 100, "5", "ACTIVE");
        long salesBefore = jdbc.queryForObject("SELECT COUNT(*) FROM sales", Long.class);
        assertThatThrownBy(() -> checkout.checkout(cash("rb-" + UUID.randomUUID(), null, line(okMed, "TABLET", "10"), line(shortMed, "TABLET", "50")), cashier))
                .isInstanceOf(BusinessRuleException.class);
        assertThat(stock(okBatch)).isEqualByComparingTo("50");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sales", Long.class)).isEqualTo(salesBefore);
    }

    @Test
    void restrictedDrugsNeedAVerifiedPrescriptionAndAPharmacist() {
        long cashier = seedUser("CASHIER");
        long pharmacist = seedUser("PHARMACIST");
        long med = medicine("H1");
        long batch = batch(med, "RX-1", 200, "100", "ACTIVE");
        long pending = prescription(med, "PENDING", pharmacist);
        long verified = prescription(med, "VERIFIED", pharmacist);

        assertThatThrownBy(() -> checkout.checkout(cash("r1-" + UUID.randomUUID(), null, line(med, "STRIP", "1")), pharmacist)).hasMessageContaining("verified prescription");
        assertThatThrownBy(() -> checkout.checkout(cash("r2-" + UUID.randomUUID(), pending, line(med, "STRIP", "1")), pharmacist)).hasMessageContaining("not been verified");
        assertThatThrownBy(() -> checkout.checkout(cash("r3-" + UUID.randomUUID(), verified, line(med, "STRIP", "1")), cashier)).hasMessageContaining("pharmacist");
        assertThat(stock(batch)).isEqualByComparingTo("100");

        checkout.checkout(cash("r4-" + UUID.randomUUID(), verified, line(med, "STRIP", "1")), pharmacist);
        assertThat(stock(batch)).isEqualByComparingTo("90");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM restricted_drug_register WHERE batch_id = ?", Long.class, batch)).isEqualTo(1L);
    }

    @Test
    void onlyAPharmacistMayOverrideFefoAndTheOverrideIsLogged() {
        long cashier = seedUser("CASHIER");
        long pharmacist = seedUser("PHARMACIST");
        long med = medicine("OTC");
        long early = batch(med, "OV-EARLY", 10, "100", "ACTIVE");
        long late = batch(med, "OV-LATE", 90, "100", "ACTIVE");
        var override = new CheckoutRequest.Line(med, "STRIP", BigDecimal.ONE, BigDecimal.ZERO, late, "Customer wants the later batch");
        assertThatThrownBy(() -> checkout.checkout(cash("o1-" + UUID.randomUUID(), null, override), cashier)).hasMessageContaining("pharmacist");
        checkout.checkout(cash("o2-" + UUID.randomUUID(), null, override), pharmacist);
        assertThat(stock(late)).isEqualByComparingTo("90");
        assertThat(stock(early)).isEqualByComparingTo("100");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM fefo_overrides WHERE actual_batch_id = ? AND suggested_batch_id = ? AND approved_by = ?", Long.class, late, early, pharmacist)).isEqualTo(1L);
    }
}
