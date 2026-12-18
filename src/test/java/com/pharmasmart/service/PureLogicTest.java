package com.pharmasmart.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.pharmasmart.exception.BusinessRuleException;
import com.pharmasmart.exception.InsufficientStockException;
import com.pharmasmart.util.CsvParser;
import org.junit.jupiter.api.Test;

/** Unit tests for the pure logic: FEFO allocation, unit conversion, GST, numbering, CSV. No Spring, no database. */
class PureLogicTest {

    private static BigDecimal d(String v) { return new BigDecimal(v); }

    // ---- FEFO ----
    private static final List<FefoAllocator.Candidate> BATCHES = List.of(
            new FefoAllocator.Candidate(1L, d("15")), new FefoAllocator.Candidate(2L, d("100")), new FefoAllocator.Candidate(3L, d("40")));

    @Test
    void fefoTakesEarliestBatchFirstAndSplitsAcrossBatches() {
        var slices = FefoAllocator.allocate(BATCHES, d("25"), null, new HashMap<>());
        assertThat(slices).extracting(FefoAllocator.Slice::batchId).containsExactly(1L, 2L);
        assertThat(slices.get(0).baseQuantity()).isEqualByComparingTo("15");
        assertThat(slices.get(1).baseQuantity()).isEqualByComparingTo("10");
    }

    @Test
    void fefoRespectsStockAlreadyTakenByEarlierLinesOfTheSameSale() {
        Map<Long, BigDecimal> consumed = new HashMap<>();
        FefoAllocator.allocate(BATCHES, d("15"), null, consumed);
        var second = FefoAllocator.allocate(BATCHES, d("5"), null, consumed);
        assertThat(second).extracting(FefoAllocator.Slice::batchId).containsExactly(2L);
    }

    @Test
    void fefoRejectsShortageAndLeavesConsumedUntouched() {
        Map<Long, BigDecimal> consumed = new HashMap<>();
        assertThatThrownBy(() -> FefoAllocator.allocate(BATCHES, d("500"), null, consumed)).isInstanceOf(InsufficientStockException.class);
        assertThat(consumed).isEmpty();
    }

    @Test
    void fefoOverrideDrawsFromChosenBatchFirst() {
        var slices = FefoAllocator.allocate(BATCHES, d("20"), 3L, new HashMap<>());
        assertThat(slices).extracting(FefoAllocator.Slice::batchId).containsExactly(3L);
        assertThatThrownBy(() -> FefoAllocator.allocate(BATCHES, d("5"), 99L, new HashMap<>())).isInstanceOf(BusinessRuleException.class);
    }

    // ---- units ----
    @Test
    void unitConversionRoundTrips() {
        assertThat(UnitConversionService.toBase(d("100"), d("2"))).isEqualByComparingTo("200");   // 2 boxes
        assertThat(UnitConversionService.toBase(d("10"), d("1.5"))).isEqualByComparingTo("15");  // 1.5 strips
        assertThat(UnitConversionService.fromBase(d("10"), d("25"))).isEqualByComparingTo("2.5");
        assertThatThrownBy(() -> UnitConversionService.toBase(d("10"), d("0.0001"))).isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> UnitConversionService.toBase(d("10"), BigDecimal.ZERO)).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void stripPriceFromPerTabletPriceNeverLosesPaise() {
        BigDecimal perTablet = UnitConversionService.pricePerBase(d("8.35"), d("10"));       // 0.8350
        assertThat(perTablet).isEqualByComparingTo("0.8350");
        assertThat(UnitConversionService.unitPrice(perTablet, d("10"))).isEqualByComparingTo("8.35");
    }

    // ---- GST ----
    @Test
    void gstSplitsIntoCgstAndSgstWithinState() {
        var r = GstCalculator.fromInclusive(d("112.00"), d("12"), false);
        assertThat(r.taxable()).isEqualByComparingTo("100.00");
        assertThat(r.cgst()).isEqualByComparingTo("6.00");
        assertThat(r.sgst()).isEqualByComparingTo("6.00");
        assertThat(r.igst()).isEqualByComparingTo("0");
        assertThat(r.taxable().add(r.totalTax())).isEqualByComparingTo(r.net());
    }

    @Test
    void gstChargesIgstBetweenStatesAndNeverLosesAPaiseOnOddAmounts() {
        var r = GstCalculator.fromInclusive(d("10.00"), d("12"), true);
        assertThat(r.igst()).isEqualByComparingTo(r.net().subtract(r.taxable()));
        assertThat(r.cgst()).isEqualByComparingTo("0");
        var odd = GstCalculator.fromInclusive(d("33.33"), d("5"), false);
        assertThat(odd.taxable().add(odd.cgst()).add(odd.sgst())).isEqualByComparingTo("33.33");
    }

    // ---- numbering and csv ----
    @Test
    void fiscalYearRunsAprilToMarch() {
        assertThat(SequenceService.fiscalYear(LocalDate.of(2026, 4, 1))).isEqualTo("2026-27");
        assertThat(SequenceService.fiscalYear(LocalDate.of(2027, 3, 31))).isEqualTo("2026-27");
        assertThat(SequenceService.fiscalYear(LocalDate.of(2027, 4, 1))).isEqualTo("2027-28");
    }

    @Test
    void csvParserHandlesQuotesAndEmbeddedCommas() {
        var rows = CsvParser.parse("medicine,batch\n\"Amox, 500\",\"B \"\"1\"\"\"\nParacetamol,B2\n");
        assertThat(rows).hasSize(3);
        assertThat(rows.get(1)).containsExactly("Amox, 500", "B \"1\"");
        assertThat(rows.get(2)).containsExactly("Paracetamol", "B2");
    }
}
