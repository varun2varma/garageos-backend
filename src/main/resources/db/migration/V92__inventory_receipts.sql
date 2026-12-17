--==========================================================
-- GarageOS - Inventory phase 2: stock-in receipts
-- V92
--
-- A receipt is drafted, then posted exactly once: posting writes one
-- STOCK_IN movement per line (reference_type RECEIPT) and updates the
-- item's weighted-average unit cost.
--==========================================================

CREATE TABLE inventory_receipt (

    id BIGSERIAL PRIMARY KEY,

    garage_id BIGINT NOT NULL,

    supplier_id BIGINT,

    supplier_invoice_number VARCHAR(60),

    received_at TIMESTAMP NOT NULL,

    status VARCHAR(20) NOT NULL,

    notes VARCHAR(500),

    total_cost_minor BIGINT NOT NULL DEFAULT 0,

    created_by_user_id BIGINT,

    posted_at TIMESTAMP,

    posted_by_user_id BIGINT,

    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

    updated_at TIMESTAMP,

    CONSTRAINT fk_inventory_receipt_garage
        FOREIGN KEY (garage_id) REFERENCES garage(id),

    CONSTRAINT fk_inventory_receipt_supplier
        FOREIGN KEY (supplier_id) REFERENCES inventory_supplier(id),

    CONSTRAINT ck_inventory_receipt_status CHECK (status IN ('DRAFT', 'POSTED')),

    CONSTRAINT ck_inventory_receipt_total CHECK (total_cost_minor >= 0)
);

CREATE INDEX idx_inventory_receipt_garage ON inventory_receipt(garage_id, received_at);

CREATE TABLE inventory_receipt_line (

    id BIGSERIAL PRIMARY KEY,

    receipt_id BIGINT NOT NULL,

    item_id BIGINT NOT NULL,

    quantity NUMERIC(12,3) NOT NULL,

    unit_cost_minor BIGINT NOT NULL,

    line_total_minor BIGINT NOT NULL,

    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

    updated_at TIMESTAMP,

    CONSTRAINT fk_inventory_receipt_line_receipt
        FOREIGN KEY (receipt_id) REFERENCES inventory_receipt(id),

    CONSTRAINT fk_inventory_receipt_line_item
        FOREIGN KEY (item_id) REFERENCES inventory_item(id),

    CONSTRAINT ck_inventory_receipt_line_qty CHECK (quantity > 0),

    CONSTRAINT ck_inventory_receipt_line_cost CHECK (unit_cost_minor >= 0 AND line_total_minor >= 0)
);

CREATE INDEX idx_inventory_receipt_line_receipt ON inventory_receipt_line(receipt_id);
