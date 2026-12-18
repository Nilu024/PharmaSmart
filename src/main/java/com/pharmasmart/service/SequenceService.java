package com.pharmasmart.service;

import java.time.Clock;
import java.time.LocalDate;

import com.pharmasmart.constants.SettingKeys;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Per-financial-year document numbers (INV/2026-27/000123). The counter row is locked with
 * SELECT ... FOR UPDATE inside the caller's transaction, so numbers are gap-free and a rolled-back
 * sale releases its number.
 */
@Service
public class SequenceService {

    public static final String INVOICE = "INVOICE";
    public static final String PURCHASE_ORDER = "PURCHASE_ORDER";
    public static final String GOODS_RECEIPT = "GOODS_RECEIPT";
    public static final String SALES_RETURN = "SALES_RETURN";
    public static final String PURCHASE_RETURN = "PURCHASE_RETURN";
    public static final String PRESCRIPTION = "PRESCRIPTION";

    private final JdbcTemplate jdbc;
    private final Clock clock;
    private final SystemSettingsService settings;

    public SequenceService(JdbcTemplate jdbc, Clock businessClock, SystemSettingsService settings) {
        this.jdbc = jdbc;
        this.clock = businessClock;
        this.settings = settings;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public String next(String docType) {
        String fy = fiscalYear(LocalDate.now(clock));
        jdbc.update("INSERT IGNORE INTO document_sequences (doc_type, fiscal_year, last_value) VALUES (?, ?, 0)", docType, fy);
        Long last = jdbc.queryForObject(
                "SELECT last_value FROM document_sequences WHERE doc_type = ? AND fiscal_year = ? FOR UPDATE", Long.class, docType, fy);
        long value = (last == null ? 0 : last) + 1;
        jdbc.update("UPDATE document_sequences SET last_value = ? WHERE doc_type = ? AND fiscal_year = ?", value, docType, fy);
        return prefix(docType) + "/" + fy + "/" + String.format("%06d", value);
    }

    /** Indian financial year: April to March, e.g. 2026-27. */
    public static String fiscalYear(LocalDate d) {
        int start = d.getMonthValue() >= 4 ? d.getYear() : d.getYear() - 1;
        return start + "-" + String.format("%02d", (start + 1) % 100);
    }

    private String prefix(String docType) {
        return switch (docType) {
            case INVOICE -> settings.get(SettingKeys.INVOICE_PREFIX, "INV");
            case PURCHASE_ORDER -> "PO";
            case GOODS_RECEIPT -> "GRN";
            case SALES_RETURN -> "SRN";
            case PURCHASE_RETURN -> "PRN";
            default -> "RX";
        };
    }
}
