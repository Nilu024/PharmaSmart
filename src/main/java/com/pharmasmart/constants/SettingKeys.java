package com.pharmasmart.constants;

/** Keys of rows in the system_settings table (seeded by Flyway V2). */
public final class SettingKeys {

    public static final String PHARMACY_NAME = "pharmacy.name";
    public static final String PHARMACY_ADDRESS = "pharmacy.address";
    public static final String PHARMACY_GSTIN = "pharmacy.gstin";
    public static final String PHARMACY_STATE_CODE = "pharmacy.state_code";
    public static final String PHARMACY_DRUG_LICENCE = "pharmacy.drug_licence";
    public static final String EXPIRY_ALERT_DAYS = "expiry.alert_days";
    public static final String INVOICE_PREFIX = "invoice.prefix";

    private SettingKeys() {
    }
}
