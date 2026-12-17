--==========================================================
-- GarageOS - Inventory phase 1: suppliers + item extensions
-- V90
--
-- Additive only. Existing columns keep their meaning:
--   inventory_item.quantity = "Available" (on the shelf).
-- New: in_progress_quantity = taken for a job card, not yet invoiced.
-- Barcodes are GarageST-generated Code 128 values, opaque and unique per garage.
--==========================================================

CREATE TABLE inventory_supplier (

    id BIGSERIAL PRIMARY KEY,

    garage_id BIGINT NOT NULL,

    name VARCHAR(150) NOT NULL,

    contact_person VARCHAR(120),

    mobile VARCHAR(20),

    email VARCHAR(150),

    gstin VARCHAR(15),

    address VARCHAR(500),

    active BOOLEAN NOT NULL DEFAULT TRUE,

    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

    updated_at TIMESTAMP,

    CONSTRAINT fk_inventory_supplier_garage
        FOREIGN KEY (garage_id) REFERENCES garage(id)
);

CREATE INDEX idx_inventory_supplier_garage ON inventory_supplier(garage_id);

ALTER TABLE inventory_item ADD COLUMN barcode_value VARCHAR(32);
ALTER TABLE inventory_item ADD COLUMN barcode_enabled BOOLEAN NOT NULL DEFAULT TRUE;
ALTER TABLE inventory_item ADD COLUMN photo_object_key VARCHAR(512);
ALTER TABLE inventory_item ADD COLUMN thumbnail_object_key VARCHAR(512);
ALTER TABLE inventory_item ADD COLUMN photo_updated_at TIMESTAMP;
ALTER TABLE inventory_item ADD COLUMN supplier_id BIGINT;
ALTER TABLE inventory_item ADD COLUMN rack_location VARCHAR(60);
ALTER TABLE inventory_item ADD COLUMN category VARCHAR(60);
ALTER TABLE inventory_item ADD COLUMN average_unit_cost_minor BIGINT;
ALTER TABLE inventory_item ADD COLUMN selling_price_minor BIGINT;
ALTER TABLE inventory_item ADD COLUMN in_progress_quantity NUMERIC(12,3) NOT NULL DEFAULT 0;

ALTER TABLE inventory_item
    ADD CONSTRAINT fk_inventory_item_supplier
        FOREIGN KEY (supplier_id) REFERENCES inventory_supplier(id);

ALTER TABLE inventory_item
    ADD CONSTRAINT ck_inventory_item_in_progress CHECK (in_progress_quantity >= 0);

ALTER TABLE inventory_item
    ADD CONSTRAINT ck_inventory_item_cost CHECK (average_unit_cost_minor IS NULL OR average_unit_cost_minor >= 0);

ALTER TABLE inventory_item
    ADD CONSTRAINT ck_inventory_item_price CHECK (selling_price_minor IS NULL OR selling_price_minor >= 0);

-- A barcode value is unique within a garage (values are never reused, even after disabling).
CREATE UNIQUE INDEX uk_inventory_item_garage_barcode
    ON inventory_item(garage_id, barcode_value) WHERE barcode_value IS NOT NULL;

CREATE INDEX idx_inventory_item_supplier ON inventory_item(supplier_id);
