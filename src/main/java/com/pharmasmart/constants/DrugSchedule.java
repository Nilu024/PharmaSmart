package com.pharmasmart.constants;

/** Values of medicines.prescription_category. Persisted as the enum name. */
public enum DrugSchedule {
    OTC(false),
    H(true),
    H1(true),
    X(true);

    private final boolean restricted;

    DrugSchedule(boolean restricted) {
        this.restricted = restricted;
    }

    /** True when dispensing needs a verified prescription and a restricted-drug register entry. */
    public boolean isRestricted() {
        return restricted;
    }
}
