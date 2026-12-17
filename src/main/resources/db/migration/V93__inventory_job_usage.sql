--==========================================================
-- GarageOS - Inventory phase 3: parts used on job cards
-- V93
--
-- Recording usage moves quantity from Available (inventory_item.quantity)
-- to In progress (inventory_item.in_progress_quantity). When the job's
-- invoice is generated the net remaining quantity becomes CONSUMED, tied
-- to that invoice id (exactly once); cancelling that invoice puts it back
-- to IN_PROGRESS. Before invoicing a part can be returned UNUSED (back to
-- Available) or DAMAGED (wastage, never back to Available).
--==========================================================

CREATE TABLE inventory_job_usage (

    id BIGSERIAL PRIMARY KEY,

    garage_id BIGINT NOT NULL,

    item_id BIGINT NOT NULL,

    job_card_id BIGINT NOT NULL,

    quantity NUMERIC(12,3) NOT NULL,

    returned_qty NUMERIC(12,3) NOT NULL DEFAULT 0,

    wasted_qty NUMERIC(12,3) NOT NULL DEFAULT 0,

    status VARCHAR(20) NOT NULL,

    unit_cost_snapshot_minor BIGINT,

    used_by_user_id BIGINT,

    used_at TIMESTAMP NOT NULL,

    consumed_at TIMESTAMP,

    invoice_id BIGINT,

    wasted_at TIMESTAMP,

    idempotency_key VARCHAR(80),

    notes VARCHAR(255),

    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

    updated_at TIMESTAMP,

    CONSTRAINT fk_inventory_job_usage_garage
        FOREIGN KEY (garage_id) REFERENCES garage(id),

    CONSTRAINT fk_inventory_job_usage_item
        FOREIGN KEY (item_id) REFERENCES inventory_item(id),

    CONSTRAINT fk_inventory_job_usage_job_card
        FOREIGN KEY (job_card_id) REFERENCES job_card(id),

    CONSTRAINT fk_inventory_job_usage_invoice
        FOREIGN KEY (invoice_id) REFERENCES invoice(id),

    CONSTRAINT ck_inventory_job_usage_status
        CHECK (status IN ('IN_PROGRESS', 'CONSUMED', 'RETURNED', 'WASTED')),

    CONSTRAINT ck_inventory_job_usage_qty CHECK (
        quantity > 0 AND returned_qty >= 0 AND wasted_qty >= 0
        AND returned_qty + wasted_qty <= quantity)
);

CREATE INDEX idx_inventory_job_usage_job ON inventory_job_usage(job_card_id, status);
CREATE INDEX idx_inventory_job_usage_item ON inventory_job_usage(item_id);
CREATE INDEX idx_inventory_job_usage_invoice ON inventory_job_usage(invoice_id);
CREATE INDEX idx_inventory_job_usage_garage_consumed ON inventory_job_usage(garage_id, consumed_at);

CREATE UNIQUE INDEX uk_inventory_job_usage_idempotency
    ON inventory_job_usage(garage_id, idempotency_key) WHERE idempotency_key IS NOT NULL;
