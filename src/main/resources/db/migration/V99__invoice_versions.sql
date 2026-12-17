-- Invoice cancellation + replacement (approved by the owner, 2026-12-17).
--
-- An unpaid invoice can be cancelled with a reason and a REPLACEMENT generated: a new invoice row that points at the
-- one it replaces (replaces_invoice_id) and carries the next version_number. The cancelled invoice is kept as it was
-- (never rewritten). Several invoices may therefore reference the same estimate, but never two LIVE ones: the old
-- UNIQUE (estimate_id) becomes a partial unique index over non-cancelled invoices.

DO
$$
DECLARE
    constraint_name text;
BEGIN
    SELECT con.conname
    INTO constraint_name
    FROM pg_constraint con
             JOIN pg_class rel ON rel.oid = con.conrelid
             JOIN pg_attribute att ON att.attrelid = rel.oid AND att.attnum = ANY (con.conkey)
    WHERE rel.relname = 'invoice'
      AND con.contype = 'u'
      AND att.attname = 'estimate_id'
      AND array_length(con.conkey, 1) = 1
    LIMIT 1;

    IF constraint_name IS NOT NULL THEN
        EXECUTE format('ALTER TABLE invoice DROP CONSTRAINT %I', constraint_name);
    END IF;
END
$$;

CREATE UNIQUE INDEX uk_invoice_one_live_per_estimate
    ON invoice (estimate_id)
    WHERE invoice_status <> 'CANCELLED';

ALTER TABLE invoice
    ADD COLUMN version_number INTEGER NOT NULL DEFAULT 1;

ALTER TABLE invoice
    ADD COLUMN replaces_invoice_id BIGINT NULL;

ALTER TABLE invoice
    ADD COLUMN cancel_reason TEXT NULL;

ALTER TABLE invoice
    ADD COLUMN cancelled_at TIMESTAMP NULL;

ALTER TABLE invoice
    ADD COLUMN cancelled_by_user_id BIGINT NULL;

ALTER TABLE invoice
    ADD CONSTRAINT fk_invoice_replaces_invoice
        FOREIGN KEY (replaces_invoice_id) REFERENCES invoice (id);

CREATE INDEX idx_invoice_replaces_invoice ON invoice (replaces_invoice_id);
