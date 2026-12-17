--==========================================================
-- GarageOS - Inventory phase 1: movement references + idempotency
-- V91
--
-- inventory_stock_movement stays append-only with its three movement
-- types (STOCK_IN / STOCK_OUT / ADJUSTMENT); these optional columns say
-- WHY a movement happened (RECEIPT, JOB_USE, JOB_RETURN, WASTAGE, COUNT,
-- MANUAL) and at what unit cost.
--==========================================================

ALTER TABLE inventory_stock_movement ADD COLUMN reference_type VARCHAR(20);
ALTER TABLE inventory_stock_movement ADD COLUMN reference_id BIGINT;
ALTER TABLE inventory_stock_movement ADD COLUMN unit_cost_snapshot_minor BIGINT;

CREATE INDEX idx_stock_movement_reference
    ON inventory_stock_movement(reference_type, reference_id);

-- One row per client idempotency key per garage: a retried stock write
-- (same key) replays the original result instead of moving stock again.
CREATE TABLE inventory_idempotency_key (

    id BIGSERIAL PRIMARY KEY,

    garage_id BIGINT NOT NULL,

    idempotency_key VARCHAR(80) NOT NULL,

    operation VARCHAR(30) NOT NULL,

    -- The id of the row the original request produced (item, usage, receipt).
    result_id BIGINT NOT NULL,

    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

    updated_at TIMESTAMP,

    CONSTRAINT fk_inventory_idempotency_garage
        FOREIGN KEY (garage_id) REFERENCES garage(id),

    CONSTRAINT uk_inventory_idempotency UNIQUE (garage_id, idempotency_key)
);
