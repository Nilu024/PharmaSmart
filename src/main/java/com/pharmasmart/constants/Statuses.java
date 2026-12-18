package com.pharmasmart.constants;

/** String values stored in status-like columns. */
public final class Statuses {
    private Statuses() { }

    public static final String ACTIVE = "ACTIVE";
    public static final String INACTIVE = "INACTIVE";
    // sales / payments
    public static final String COMPLETED = "COMPLETED";
    public static final String PAID = "PAID";
    // prescriptions
    public static final String PENDING = "PENDING";
    public static final String VERIFIED = "VERIFIED";
    public static final String REJECTED = "REJECTED";
    // purchase orders / receipts / returns
    public static final String DRAFT = "DRAFT";
    public static final String ORDERED = "ORDERED";
    public static final String PARTIALLY_RECEIVED = "PARTIALLY_RECEIVED";
    public static final String RECEIVED = "RECEIVED";
    public static final String CANCELLED = "CANCELLED";
    // expiry actions
    public static final String OPEN = "OPEN";
    public static final String DECIDED = "DECIDED";
    // stock movement types
    public static final String MV_PURCHASE = "PURCHASE";
    public static final String MV_SALE = "SALE";
    public static final String MV_RETURN = "RETURN";
    public static final String MV_DAMAGE = "DAMAGE";
    public static final String MV_ADJUSTMENT = "ADJUSTMENT";
    public static final String MV_OPENING = "OPENING_STOCK";
    public static final String MV_WRITE_OFF = "WRITE_OFF";
    public static final String MV_TRANSFER_OUT = "TRANSFER_OUT";
    public static final String MV_PURCHASE_RETURN = "PURCHASE_RETURN";
}
