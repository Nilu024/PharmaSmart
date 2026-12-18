-- =====================================================================
-- PharmaSmart  V1: complete schema (33 domain tables + 2 technical tables)
-- Source of truth: PharmaSmart Database Design PDF (33 tables) plus the
-- approved additions listed in README.md ("Schema notes").
-- Conventions: BIGINT PKs, DECIMAL(12,3) quantities, DECIMAL(12,2) money,
-- enum-like columns stored as UPPERCASE strings.
-- =====================================================================

-- ---------- 1. Users and roles ----------
CREATE TABLE users (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    full_name   VARCHAR(100) NOT NULL,
    email       VARCHAR(150) NOT NULL,
    password    VARCHAR(255) NOT NULL COMMENT 'BCrypt hash',
    phone       VARCHAR(20)  NULL,
    status      VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE' COMMENT 'ACTIVE or INACTIVE',
    created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT uq_users_email UNIQUE (email)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE roles (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    role_name   VARCHAR(50)  NOT NULL,
    description VARCHAR(255) NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_roles_role_name UNIQUE (role_name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE user_roles (
    user_id BIGINT NOT NULL,
    role_id BIGINT NOT NULL,
    PRIMARY KEY (user_id, role_id),
    CONSTRAINT fk_user_roles_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT fk_user_roles_role FOREIGN KEY (role_id) REFERENCES roles (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- ---------- 2. Medicine master data ----------
CREATE TABLE categories (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    category_name VARCHAR(100) NOT NULL,
    description   VARCHAR(255) NULL,
    status        VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE',
    PRIMARY KEY (id),
    KEY idx_categories_name (category_name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE manufacturers (
    id                BIGINT       NOT NULL AUTO_INCREMENT,
    manufacturer_name VARCHAR(150) NOT NULL,
    contact_number    VARCHAR(20)  NULL,
    email             VARCHAR(150) NULL,
    address           TEXT         NULL,
    PRIMARY KEY (id),
    KEY idx_manufacturers_name (manufacturer_name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE medicines (
    id                    BIGINT        NOT NULL AUTO_INCREMENT,
    medicine_name         VARCHAR(150)  NOT NULL,
    brand_name            VARCHAR(150)  NULL,
    category_id           BIGINT        NULL,
    manufacturer_id       BIGINT        NULL,
    dosage_form           VARCHAR(50)   NULL,
    strength              VARCHAR(50)   NULL,
    prescription_category VARCHAR(30)   NOT NULL DEFAULT 'OTC' COMMENT 'OTC, H, H1 or X',
    hsn_code              VARCHAR(20)   NULL,
    gst_rate              DECIMAL(5,2)  NOT NULL DEFAULT 0.00,
    pack_size             INT           NULL COMMENT 'Display metadata; medicine_units drives conversion',
    reorder_level         DECIMAL(12,3) NOT NULL DEFAULT 0.000 COMMENT 'In base units',
    status                VARCHAR(20)   NOT NULL DEFAULT 'ACTIVE',
    barcode               VARCHAR(50)   NULL COMMENT 'Added: EAN/GTIN for barcode-friendly search',
    PRIMARY KEY (id),
    CONSTRAINT uq_medicines_barcode UNIQUE (barcode),
    CONSTRAINT fk_medicines_category     FOREIGN KEY (category_id)     REFERENCES categories (id),
    CONSTRAINT fk_medicines_manufacturer FOREIGN KEY (manufacturer_id) REFERENCES manufacturers (id),
    CONSTRAINT chk_medicines_schedule CHECK (prescription_category IN ('OTC', 'H', 'H1', 'X')),
    CONSTRAINT chk_medicines_gst CHECK (gst_rate >= 0 AND gst_rate <= 100),
    KEY idx_medicines_name (medicine_name),
    KEY idx_medicines_brand (brand_name),
    KEY idx_medicines_category (category_id),
    KEY idx_medicines_manufacturer (manufacturer_id),
    KEY idx_medicines_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE active_ingredients (
    id              BIGINT       NOT NULL AUTO_INCREMENT,
    ingredient_name VARCHAR(150) NOT NULL,
    standard_name   VARCHAR(150) NULL,
    description     TEXT         NULL,
    PRIMARY KEY (id),
    KEY idx_ingredients_name (ingredient_name),
    KEY idx_ingredients_standard (standard_name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE medicine_ingredients (
    id             BIGINT        NOT NULL AUTO_INCREMENT,
    medicine_id    BIGINT        NOT NULL,
    ingredient_id  BIGINT        NOT NULL,
    strength_value DECIMAL(10,3) NULL,
    strength_unit  VARCHAR(30)   NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_medicine_ingredient UNIQUE (medicine_id, ingredient_id),
    CONSTRAINT fk_med_ingr_medicine   FOREIGN KEY (medicine_id)   REFERENCES medicines (id),
    CONSTRAINT fk_med_ingr_ingredient FOREIGN KEY (ingredient_id) REFERENCES active_ingredients (id),
    KEY idx_med_ingr_ingredient (ingredient_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE medicine_units (
    id                  BIGINT        NOT NULL AUTO_INCREMENT,
    medicine_id         BIGINT        NOT NULL,
    unit_name           VARCHAR(30)   NOT NULL COMMENT 'BOX, STRIP, TABLET ...',
    units_per_base_unit DECIMAL(12,3) NOT NULL COMMENT 'Base units contained in ONE of this unit (TABLET=1, STRIP=10, BOX=100)',
    is_base_unit        TINYINT(1)    NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uq_medicine_unit UNIQUE (medicine_id, unit_name),
    CONSTRAINT fk_medicine_units_medicine FOREIGN KEY (medicine_id) REFERENCES medicines (id),
    CONSTRAINT chk_medicine_units_factor CHECK (units_per_base_unit > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- ---------- 3. Inventory ----------
-- Price columns on batches are PER BASE UNIT and carry 4 decimals so that
-- per-tablet prices round-trip to strip/box prices without exceeding MRP.
CREATE TABLE medicine_batches (
    id                 BIGINT        NOT NULL AUTO_INCREMENT,
    medicine_id        BIGINT        NOT NULL,
    batch_number       VARCHAR(100)  NOT NULL,
    manufacturing_date DATE          NULL,
    expiry_date        DATE          NOT NULL,
    purchase_price     DECIMAL(12,4) NOT NULL DEFAULT 0.0000 COMMENT 'Per base unit',
    mrp                DECIMAL(12,4) NOT NULL DEFAULT 0.0000 COMMENT 'Per base unit',
    selling_price      DECIMAL(12,4) NOT NULL DEFAULT 0.0000 COMMENT 'Per base unit',
    available_quantity DECIMAL(12,3) NOT NULL DEFAULT 0.000 COMMENT 'Base units',
    reserved_quantity  DECIMAL(12,3) NOT NULL DEFAULT 0.000 COMMENT 'Base units',
    version            BIGINT        NOT NULL DEFAULT 0 COMMENT 'JPA optimistic lock',
    status             VARCHAR(30)   NOT NULL DEFAULT 'ACTIVE' COMMENT 'ACTIVE, QUARANTINED, RECALLED, EXPIRED',
    PRIMARY KEY (id),
    CONSTRAINT uq_batch_medicine_number UNIQUE (medicine_id, batch_number),
    CONSTRAINT fk_batches_medicine FOREIGN KEY (medicine_id) REFERENCES medicines (id),
    CONSTRAINT chk_batches_available_nonneg CHECK (available_quantity >= 0),
    CONSTRAINT chk_batches_reserved_nonneg  CHECK (reserved_quantity >= 0),
    CONSTRAINT chk_batches_status CHECK (status IN ('ACTIVE', 'QUARANTINED', 'RECALLED', 'EXPIRED')),
    -- Serves FEFO allocation: eligible batches of a medicine ordered by expiry
    KEY idx_batches_fefo (medicine_id, status, expiry_date),
    KEY idx_batches_expiry (expiry_date, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE stock_movements (
    id                BIGINT        NOT NULL AUTO_INCREMENT,
    batch_id          BIGINT        NOT NULL,
    movement_type     VARCHAR(30)   NOT NULL COMMENT 'PURCHASE, SALE, RETURN, DAMAGE, ADJUSTMENT, OPENING_STOCK, WRITE_OFF, TRANSFER_OUT, PURCHASE_RETURN',
    quantity          DECIMAL(12,3) NOT NULL COMMENT 'Base units; signed by direction',
    reference_type    VARCHAR(50)   NULL,
    reference_id      BIGINT        NULL,
    previous_quantity DECIMAL(12,3) NOT NULL,
    new_quantity      DECIMAL(12,3) NOT NULL,
    performed_by      BIGINT        NULL,
    reason            TEXT          NULL,
    created_at        DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT fk_stock_mov_batch FOREIGN KEY (batch_id)     REFERENCES medicine_batches (id),
    CONSTRAINT fk_stock_mov_user  FOREIGN KEY (performed_by) REFERENCES users (id),
    KEY idx_stock_mov_batch (batch_id, created_at),
    KEY idx_stock_mov_ref (reference_type, reference_id),
    KEY idx_stock_mov_created (created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- ---------- 4. Suppliers and purchasing ----------
CREATE TABLE suppliers (
    id             BIGINT       NOT NULL AUTO_INCREMENT,
    supplier_name  VARCHAR(150) NOT NULL,
    contact_person VARCHAR(100) NULL,
    phone          VARCHAR(20)  NULL,
    email          VARCHAR(150) NULL,
    gst_number     VARCHAR(30)  NULL,
    address        TEXT         NULL,
    status         VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE',
    PRIMARY KEY (id),
    KEY idx_suppliers_name (supplier_name),
    KEY idx_suppliers_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE purchase_orders (
    id                     BIGINT        NOT NULL AUTO_INCREMENT,
    order_number           VARCHAR(50)   NOT NULL,
    supplier_id            BIGINT        NOT NULL,
    order_date             DATE          NOT NULL,
    expected_delivery_date DATE          NULL,
    total_amount           DECIMAL(12,2) NOT NULL DEFAULT 0.00,
    status                 VARCHAR(30)   NOT NULL DEFAULT 'DRAFT',
    created_by             BIGINT        NULL,
    created_at             DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT uq_po_number UNIQUE (order_number),
    CONSTRAINT fk_po_supplier FOREIGN KEY (supplier_id) REFERENCES suppliers (id),
    CONSTRAINT fk_po_created_by FOREIGN KEY (created_by) REFERENCES users (id),
    KEY idx_po_supplier (supplier_id),
    KEY idx_po_status_date (status, order_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE purchase_order_items (
    id                  BIGINT        NOT NULL AUTO_INCREMENT,
    purchase_order_id   BIGINT        NOT NULL,
    medicine_id         BIGINT        NOT NULL,
    ordered_quantity    DECIMAL(12,3) NOT NULL,
    unit_purchase_price DECIMAL(12,2) NOT NULL,
    expected_mrp        DECIMAL(12,2) NULL,
    tax_rate            DECIMAL(5,2)  NOT NULL DEFAULT 0.00,
    total_amount        DECIMAL(12,2) NOT NULL DEFAULT 0.00,
    PRIMARY KEY (id),
    CONSTRAINT fk_poi_order    FOREIGN KEY (purchase_order_id) REFERENCES purchase_orders (id),
    CONSTRAINT fk_poi_medicine FOREIGN KEY (medicine_id)       REFERENCES medicines (id),
    CONSTRAINT chk_poi_qty CHECK (ordered_quantity > 0),
    KEY idx_poi_order (purchase_order_id),
    KEY idx_poi_medicine (medicine_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE goods_receipts (
    id                      BIGINT        NOT NULL AUTO_INCREMENT,
    receipt_number          VARCHAR(50)   NOT NULL,
    purchase_order_id       BIGINT        NULL COMMENT 'NULL allowed for opening-stock and ad-hoc receipts',
    supplier_invoice_number VARCHAR(100)  NULL,
    received_date           DATE          NOT NULL,
    received_by             BIGINT        NULL,
    total_received_value    DECIMAL(12,2) NOT NULL DEFAULT 0.00,
    status                  VARCHAR(30)   NOT NULL DEFAULT 'RECEIVED',
    PRIMARY KEY (id),
    CONSTRAINT uq_receipt_number UNIQUE (receipt_number),
    CONSTRAINT fk_gr_po   FOREIGN KEY (purchase_order_id) REFERENCES purchase_orders (id),
    CONSTRAINT fk_gr_user FOREIGN KEY (received_by)       REFERENCES users (id),
    KEY idx_gr_po (purchase_order_id),
    KEY idx_gr_received_date (received_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE goods_receipt_items (
    id                     BIGINT        NOT NULL AUTO_INCREMENT,
    goods_receipt_id       BIGINT        NOT NULL,
    purchase_order_item_id BIGINT        NULL,
    medicine_id            BIGINT        NOT NULL,
    batch_number           VARCHAR(100)  NOT NULL,
    manufacturing_date     DATE          NULL,
    expiry_date            DATE          NOT NULL,
    received_quantity      DECIMAL(12,3) NOT NULL,
    accepted_quantity      DECIMAL(12,3) NOT NULL,
    rejected_quantity      DECIMAL(12,3) NOT NULL DEFAULT 0.000,
    purchase_price         DECIMAL(12,4) NOT NULL COMMENT 'Per base unit',
    mrp                    DECIMAL(12,4) NOT NULL COMMENT 'Per base unit',
    batch_id               BIGINT        NULL COMMENT 'Batch created or topped up by this line',
    PRIMARY KEY (id),
    CONSTRAINT fk_gri_receipt  FOREIGN KEY (goods_receipt_id)       REFERENCES goods_receipts (id),
    CONSTRAINT fk_gri_poi      FOREIGN KEY (purchase_order_item_id) REFERENCES purchase_order_items (id),
    CONSTRAINT fk_gri_medicine FOREIGN KEY (medicine_id)            REFERENCES medicines (id),
    CONSTRAINT fk_gri_batch    FOREIGN KEY (batch_id)               REFERENCES medicine_batches (id),
    CONSTRAINT chk_gri_qty CHECK (received_quantity >= 0 AND accepted_quantity >= 0 AND rejected_quantity >= 0),
    KEY idx_gri_receipt (goods_receipt_id),
    KEY idx_gri_medicine (medicine_id),
    KEY idx_gri_batch (batch_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- ---------- 5. Customers, sales, payments ----------
CREATE TABLE customers (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    customer_name VARCHAR(150) NOT NULL,
    phone         VARCHAR(20)  NULL,
    email         VARCHAR(150) NULL,
    address       TEXT         NULL,
    state_code    VARCHAR(2)   NULL COMMENT 'Added: GST state code, drives CGST+SGST vs IGST',
    gstin         VARCHAR(15)  NULL COMMENT 'Added: optional buyer GSTIN',
    created_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_customers_name (customer_name),
    KEY idx_customers_phone (phone)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE sales (
    id              BIGINT        NOT NULL AUTO_INCREMENT,
    invoice_number  VARCHAR(50)   NOT NULL,
    customer_id     BIGINT        NULL,
    cashier_id      BIGINT        NOT NULL,
    sale_date       DATETIME      NOT NULL,
    subtotal        DECIMAL(12,2) NOT NULL DEFAULT 0.00,
    discount_amount DECIMAL(12,2) NOT NULL DEFAULT 0.00,
    tax_amount      DECIMAL(12,2) NOT NULL DEFAULT 0.00,
    grand_total     DECIMAL(12,2) NOT NULL DEFAULT 0.00,
    payment_status  VARCHAR(30)   NOT NULL DEFAULT 'PAID',
    sale_status     VARCHAR(30)   NOT NULL DEFAULT 'COMPLETED',
    idempotency_key VARCHAR(100)  NOT NULL,
    created_at      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT uq_sales_invoice UNIQUE (invoice_number),
    CONSTRAINT uq_sales_idempotency UNIQUE (idempotency_key),
    CONSTRAINT fk_sales_customer FOREIGN KEY (customer_id) REFERENCES customers (id),
    CONSTRAINT fk_sales_cashier  FOREIGN KEY (cashier_id)  REFERENCES users (id),
    KEY idx_sales_date (sale_date),
    KEY idx_sales_customer (customer_id),
    KEY idx_sales_cashier (cashier_id),
    KEY idx_sales_status_date (sale_status, sale_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- One row per batch slice: a billed line that FEFO splits across batches becomes several rows.
CREATE TABLE sale_items (
    id              BIGINT        NOT NULL AUTO_INCREMENT,
    sale_id         BIGINT        NOT NULL,
    medicine_id     BIGINT        NOT NULL,
    batch_id        BIGINT        NOT NULL,
    unit_sold       VARCHAR(30)   NOT NULL,
    quantity        DECIMAL(12,3) NOT NULL COMMENT 'In the selected unit',
    base_quantity   DECIMAL(12,3) NOT NULL COMMENT 'In base units',
    unit_price      DECIMAL(12,2) NOT NULL COMMENT 'Per selected unit',
    discount_amount DECIMAL(12,2) NOT NULL DEFAULT 0.00,
    tax_rate        DECIMAL(5,2)  NOT NULL DEFAULT 0.00,
    hsn_code        VARCHAR(20)   NULL,
    cgst_amount     DECIMAL(12,2) NOT NULL DEFAULT 0.00,
    sgst_amount     DECIMAL(12,2) NOT NULL DEFAULT 0.00,
    igst_amount     DECIMAL(12,2) NOT NULL DEFAULT 0.00,
    total_amount    DECIMAL(12,2) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_si_sale     FOREIGN KEY (sale_id)     REFERENCES sales (id),
    CONSTRAINT fk_si_medicine FOREIGN KEY (medicine_id) REFERENCES medicines (id),
    CONSTRAINT fk_si_batch    FOREIGN KEY (batch_id)    REFERENCES medicine_batches (id),
    CONSTRAINT chk_si_qty CHECK (quantity > 0 AND base_quantity > 0),
    KEY idx_si_sale (sale_id),
    KEY idx_si_medicine (medicine_id),
    KEY idx_si_batch (batch_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE payments (
    id                    BIGINT        NOT NULL AUTO_INCREMENT,
    sale_id               BIGINT        NOT NULL,
    payment_method        VARCHAR(30)   NOT NULL COMMENT 'CASH, UPI, CARD',
    amount                DECIMAL(12,2) NOT NULL,
    transaction_reference VARCHAR(100)  NULL,
    payment_date          DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    payment_status        VARCHAR(30)   NOT NULL DEFAULT 'PAID',
    PRIMARY KEY (id),
    CONSTRAINT fk_payments_sale FOREIGN KEY (sale_id) REFERENCES sales (id),
    CONSTRAINT chk_payments_amount CHECK (amount >= 0),
    KEY idx_payments_sale (sale_id),
    KEY idx_payments_date (payment_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- ---------- 6. FEFO overrides and expiry actions ----------
CREATE TABLE fefo_overrides (
    id                 BIGINT   NOT NULL AUTO_INCREMENT,
    sale_item_id       BIGINT   NOT NULL,
    suggested_batch_id BIGINT   NOT NULL,
    actual_batch_id    BIGINT   NOT NULL,
    reason             TEXT     NOT NULL,
    approved_by        BIGINT   NOT NULL,
    created_at         DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT fk_fo_sale_item FOREIGN KEY (sale_item_id)       REFERENCES sale_items (id),
    CONSTRAINT fk_fo_suggested FOREIGN KEY (suggested_batch_id) REFERENCES medicine_batches (id),
    CONSTRAINT fk_fo_actual    FOREIGN KEY (actual_batch_id)    REFERENCES medicine_batches (id),
    CONSTRAINT fk_fo_approver  FOREIGN KEY (approved_by)        REFERENCES users (id),
    KEY idx_fo_sale_item (sale_item_id),
    KEY idx_fo_approver (approved_by)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE expiry_actions (
    id            BIGINT        NOT NULL AUTO_INCREMENT,
    batch_id      BIGINT        NOT NULL,
    action_type   VARCHAR(30)   NULL COMMENT 'SUPPLIER_RETURN, DISCOUNT, TRANSFER, WRITE_OFF; NULL until decided',
    value_at_risk DECIMAL(12,2) NOT NULL DEFAULT 0.00,
    status        VARCHAR(30)   NOT NULL DEFAULT 'OPEN',
    decided_by    BIGINT        NULL,
    decision_date DATETIME      NULL,
    remarks       TEXT          NULL,
    created_at    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT 'Added: when the action was opened',
    PRIMARY KEY (id),
    CONSTRAINT fk_ea_batch   FOREIGN KEY (batch_id)   REFERENCES medicine_batches (id),
    CONSTRAINT fk_ea_decider FOREIGN KEY (decided_by) REFERENCES users (id),
    KEY idx_ea_batch (batch_id),
    KEY idx_ea_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- ---------- 7. Prescriptions and restricted drug register ----------
CREATE TABLE prescriptions (
    id                         BIGINT       NOT NULL AUTO_INCREMENT,
    prescription_number        VARCHAR(50)  NOT NULL,
    customer_id                BIGINT       NULL,
    doctor_name                VARCHAR(150) NOT NULL,
    doctor_registration_number VARCHAR(100) NOT NULL,
    prescription_date          DATE         NOT NULL,
    document_path              VARCHAR(500) NULL,
    document_content_type      VARCHAR(100) NULL COMMENT 'Added: upload metadata',
    document_size_bytes        BIGINT       NULL COMMENT 'Added: upload metadata',
    document_sha256            CHAR(64)     NULL COMMENT 'Added: upload integrity hash',
    verified_by                BIGINT       NULL,
    verification_status        VARCHAR(30)  NOT NULL DEFAULT 'PENDING',
    created_at                 DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT uq_prescription_number UNIQUE (prescription_number),
    CONSTRAINT fk_rx_customer FOREIGN KEY (customer_id) REFERENCES customers (id),
    CONSTRAINT fk_rx_verifier FOREIGN KEY (verified_by) REFERENCES users (id),
    KEY idx_rx_customer (customer_id),
    KEY idx_rx_status (verification_status),
    KEY idx_rx_date (prescription_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE prescription_items (
    id                  BIGINT        NOT NULL AUTO_INCREMENT,
    prescription_id     BIGINT        NOT NULL,
    medicine_id         BIGINT        NOT NULL,
    prescribed_quantity DECIMAL(12,3) NULL,
    dosage_instructions TEXT          NULL,
    duration            VARCHAR(50)   NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_rxi_prescription FOREIGN KEY (prescription_id) REFERENCES prescriptions (id),
    CONSTRAINT fk_rxi_medicine     FOREIGN KEY (medicine_id)     REFERENCES medicines (id),
    KEY idx_rxi_prescription (prescription_id),
    KEY idx_rxi_medicine (medicine_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- Legally required fields must be verified before production use (see README).
CREATE TABLE restricted_drug_register (
    id                         BIGINT        NOT NULL AUTO_INCREMENT,
    sale_id                    BIGINT        NOT NULL,
    sale_item_id               BIGINT        NOT NULL,
    prescription_id            BIGINT        NOT NULL,
    medicine_id                BIGINT        NOT NULL,
    batch_id                   BIGINT        NOT NULL,
    patient_name               VARCHAR(150)  NOT NULL,
    patient_address            TEXT          NULL COMMENT 'Added: provisional, confirm against the current Drugs and Cosmetics Rules',
    prescriber_name            VARCHAR(150)  NOT NULL,
    prescriber_registration_no VARCHAR(100)  NOT NULL,
    quantity_dispensed         DECIMAL(12,3) NOT NULL,
    dispensed_by               BIGINT        NOT NULL,
    dispensed_at               DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT fk_rdr_sale         FOREIGN KEY (sale_id)         REFERENCES sales (id),
    CONSTRAINT fk_rdr_sale_item    FOREIGN KEY (sale_item_id)    REFERENCES sale_items (id),
    CONSTRAINT fk_rdr_prescription FOREIGN KEY (prescription_id) REFERENCES prescriptions (id),
    CONSTRAINT fk_rdr_medicine     FOREIGN KEY (medicine_id)     REFERENCES medicines (id),
    CONSTRAINT fk_rdr_batch        FOREIGN KEY (batch_id)        REFERENCES medicine_batches (id),
    CONSTRAINT fk_rdr_dispenser    FOREIGN KEY (dispensed_by)    REFERENCES users (id),
    KEY idx_rdr_sale (sale_id),
    KEY idx_rdr_medicine (medicine_id),
    KEY idx_rdr_dispensed_at (dispensed_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- ---------- 8. Returns ----------
CREATE TABLE sales_returns (
    id           BIGINT        NOT NULL AUTO_INCREMENT,
    return_number VARCHAR(50)  NOT NULL,
    sale_id      BIGINT        NOT NULL,
    returned_by  BIGINT        NOT NULL,
    return_date  DATETIME      NOT NULL,
    total_refund DECIMAL(12,2) NOT NULL DEFAULT 0.00,
    reason       TEXT          NULL,
    status       VARCHAR(30)   NOT NULL DEFAULT 'PENDING',
    PRIMARY KEY (id),
    CONSTRAINT uq_sales_return_number UNIQUE (return_number),
    CONSTRAINT fk_sr_sale FOREIGN KEY (sale_id)     REFERENCES sales (id),
    CONSTRAINT fk_sr_user FOREIGN KEY (returned_by) REFERENCES users (id),
    KEY idx_sr_sale (sale_id),
    KEY idx_sr_date (return_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE sales_return_items (
    id               BIGINT        NOT NULL AUTO_INCREMENT,
    sales_return_id  BIGINT        NOT NULL,
    sale_item_id     BIGINT        NOT NULL,
    batch_id         BIGINT        NOT NULL,
    return_quantity  DECIMAL(12,3) NOT NULL,
    item_condition   VARCHAR(50)   NULL COMMENT 'Maps to column "condition" in the design PDF; CONDITION is a reserved word in MySQL',
    restock_quantity DECIMAL(12,3) NOT NULL DEFAULT 0.000,
    PRIMARY KEY (id),
    CONSTRAINT fk_sri_return    FOREIGN KEY (sales_return_id) REFERENCES sales_returns (id),
    CONSTRAINT fk_sri_sale_item FOREIGN KEY (sale_item_id)    REFERENCES sale_items (id),
    CONSTRAINT fk_sri_batch     FOREIGN KEY (batch_id)        REFERENCES medicine_batches (id),
    CONSTRAINT chk_sri_qty CHECK (return_quantity > 0 AND restock_quantity >= 0 AND restock_quantity <= return_quantity),
    KEY idx_sri_return (sales_return_id),
    KEY idx_sri_sale_item (sale_item_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE purchase_returns (
    id                BIGINT        NOT NULL AUTO_INCREMENT,
    supplier_id       BIGINT        NOT NULL,
    purchase_order_id BIGINT        NULL,
    return_number     VARCHAR(50)   NOT NULL,
    return_date       DATE          NOT NULL,
    reason            TEXT          NULL,
    total_amount      DECIMAL(12,2) NOT NULL DEFAULT 0.00,
    status            VARCHAR(30)   NOT NULL DEFAULT 'DRAFT',
    PRIMARY KEY (id),
    CONSTRAINT uq_purchase_return_number UNIQUE (return_number),
    CONSTRAINT fk_pr_supplier FOREIGN KEY (supplier_id)       REFERENCES suppliers (id),
    CONSTRAINT fk_pr_po       FOREIGN KEY (purchase_order_id) REFERENCES purchase_orders (id),
    KEY idx_pr_supplier (supplier_id),
    KEY idx_pr_date (return_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE purchase_return_items (
    id                 BIGINT        NOT NULL AUTO_INCREMENT,
    purchase_return_id BIGINT        NOT NULL,
    batch_id           BIGINT        NOT NULL,
    quantity           DECIMAL(12,3) NOT NULL,
    unit_price         DECIMAL(12,4) NOT NULL COMMENT 'Per base unit',
    total_amount       DECIMAL(12,2) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_pri_return FOREIGN KEY (purchase_return_id) REFERENCES purchase_returns (id),
    CONSTRAINT fk_pri_batch  FOREIGN KEY (batch_id)           REFERENCES medicine_batches (id),
    CONSTRAINT chk_pri_qty CHECK (quantity > 0),
    KEY idx_pri_return (purchase_return_id),
    KEY idx_pri_batch (batch_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- ---------- 9. Notifications, reorder suggestions, audit, settings ----------
CREATE TABLE notifications (
    id                BIGINT       NOT NULL AUTO_INCREMENT,
    title             VARCHAR(150) NOT NULL,
    message           TEXT         NOT NULL,
    notification_type VARCHAR(50)  NOT NULL,
    recipient_id      BIGINT       NULL COMMENT 'NULL = visible to all authorised users',
    reference_type    VARCHAR(50)  NULL,
    reference_id      BIGINT       NULL,
    is_read           TINYINT(1)   NOT NULL DEFAULT 0,
    created_at        DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT fk_notif_recipient FOREIGN KEY (recipient_id) REFERENCES users (id),
    KEY idx_notif_recipient_read (recipient_id, is_read),
    KEY idx_notif_created (created_at),
    KEY idx_notif_ref (reference_type, reference_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE reorder_suggestions (
    id                    BIGINT        NOT NULL AUTO_INCREMENT,
    medicine_id           BIGINT        NOT NULL,
    suggested_quantity    DECIMAL(12,3) NOT NULL,
    current_stock         DECIMAL(12,3) NOT NULL,
    average_daily_sales   DECIMAL(12,3) NOT NULL DEFAULT 0.000,
    lead_time_days        INT           NULL,
    suggested_supplier_id BIGINT        NULL,
    status                VARCHAR(30)   NOT NULL DEFAULT 'PENDING',
    generated_at          DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    reviewed_by           BIGINT        NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_rs_medicine FOREIGN KEY (medicine_id)           REFERENCES medicines (id),
    CONSTRAINT fk_rs_supplier FOREIGN KEY (suggested_supplier_id) REFERENCES suppliers (id),
    CONSTRAINT fk_rs_reviewer FOREIGN KEY (reviewed_by)           REFERENCES users (id),
    KEY idx_rs_medicine (medicine_id),
    KEY idx_rs_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE audit_logs (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    user_id     BIGINT       NULL COMMENT 'NULL for system jobs and unknown-user login failures',
    action      VARCHAR(100) NOT NULL,
    entity_name VARCHAR(100) NULL,
    entity_id   BIGINT       NULL,
    old_values  JSON         NULL,
    new_values  JSON         NULL,
    ip_address  VARCHAR(50)  NULL,
    created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT fk_audit_user FOREIGN KEY (user_id) REFERENCES users (id),
    KEY idx_audit_user (user_id),
    KEY idx_audit_entity (entity_name, entity_id),
    KEY idx_audit_action (action),
    KEY idx_audit_created (created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE system_settings (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    setting_key   VARCHAR(100) NOT NULL,
    setting_value TEXT         NULL,
    description   VARCHAR(255) NULL,
    updated_by    BIGINT       NULL,
    updated_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT uq_settings_key UNIQUE (setting_key),
    CONSTRAINT fk_settings_user FOREIGN KEY (updated_by) REFERENCES users (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- ---------- 10. Technical tables (not part of the 33 domain tables) ----------
-- ShedLock: coordinates @Scheduled jobs across instances (wired up in Phase 6).
CREATE TABLE shedlock (
    name       VARCHAR(64)  NOT NULL,
    lock_until TIMESTAMP(3) NOT NULL,
    locked_at  TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    locked_by  VARCHAR(255) NOT NULL,
    PRIMARY KEY (name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- Gap-free per-financial-year counters for invoice, PO, receipt and return numbers.
-- Rows are locked with SELECT ... FOR UPDATE inside the business transaction.
CREATE TABLE document_sequences (
    doc_type    VARCHAR(30) NOT NULL COMMENT 'INVOICE, PURCHASE_ORDER, GOODS_RECEIPT, SALES_RETURN, PURCHASE_RETURN, PRESCRIPTION',
    fiscal_year VARCHAR(9)  NOT NULL COMMENT 'e.g. 2026-27',
    `last_value` BIGINT     NOT NULL DEFAULT 0,
    PRIMARY KEY (doc_type, fiscal_year)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- ---------- 11. Append-only protection ----------
-- Audit records and the restricted drug register can be inserted but never changed or removed
-- by application code. (TRUNCATE is not covered by triggers: withhold DROP/TRUNCATE/UPDATE/DELETE
-- grants from the application database user in production.)
CREATE TRIGGER trg_audit_logs_no_update BEFORE UPDATE ON audit_logs
    FOR EACH ROW SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'audit_logs is append-only: UPDATE is not permitted';

CREATE TRIGGER trg_audit_logs_no_delete BEFORE DELETE ON audit_logs
    FOR EACH ROW SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'audit_logs is append-only: DELETE is not permitted';

CREATE TRIGGER trg_rdr_no_update BEFORE UPDATE ON restricted_drug_register
    FOR EACH ROW SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'restricted_drug_register is append-only: UPDATE is not permitted';

CREATE TRIGGER trg_rdr_no_delete BEFORE DELETE ON restricted_drug_register
    FOR EACH ROW SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'restricted_drug_register is append-only: DELETE is not permitted';
