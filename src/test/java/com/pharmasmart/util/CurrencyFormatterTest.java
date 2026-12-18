package com.pharmasmart.util;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

class CurrencyFormatterTest {

    private final CurrencyFormatter formatter = new CurrencyFormatter();

    @Test
    void usesIndianGrouping() {
        assertThat(formatter.format(new BigDecimal("0"))).isEqualTo("\u20B90.00");
        assertThat(formatter.format(new BigDecimal("999.5"))).isEqualTo("\u20B9999.50");
        assertThat(formatter.format(new BigDecimal("1000"))).isEqualTo("\u20B91,000.00");
        assertThat(formatter.format(new BigDecimal("123456.789"))).isEqualTo("\u20B91,23,456.79");
        assertThat(formatter.format(new BigDecimal("12345678.9"))).isEqualTo("\u20B91,23,45,678.90");
    }

    @Test
    void handlesNullAndNegativeValues() {
        assertThat(formatter.format(null)).isEqualTo("\u20B90.00");
        assertThat(formatter.format(new BigDecimal("-2500.5"))).isEqualTo("-\u20B92,500.50");
    }
}
