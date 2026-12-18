-- Purchase order lines are entered in a purchase unit (box/strip/tablet) but stored in base units.
-- Prices are per base unit with 4 decimals, consistent with medicine_batches.
ALTER TABLE purchase_order_items
    MODIFY unit_purchase_price DECIMAL(12,4) NOT NULL COMMENT 'Per base unit',
    MODIFY expected_mrp        DECIMAL(12,4) NULL     COMMENT 'Per base unit',
    ADD COLUMN unit_name             VARCHAR(30)   NULL COMMENT 'Unit the line was ordered in',
    ADD COLUMN ordered_unit_quantity DECIMAL(12,3) NULL COMMENT 'Quantity in unit_name';
