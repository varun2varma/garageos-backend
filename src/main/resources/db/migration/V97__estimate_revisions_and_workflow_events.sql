-- Job-card revision workflows (approved by the owner, 2026-12-17).
--
-- 1. Estimates become versioned: ORIGINAL (every existing row), REVISION (a new version of a not-yet-approved
--    estimate; the old one becomes SUPERSEDED) and SUPPLEMENTARY (additional work after the original was approved;
--    the approved original is never rewritten). parent_estimate_id links a revision / supplementary estimate to the
--    estimate it follows; revision_number orders them; revision_reason is the staff reason shown to the customer.
-- 2. job_card_workflow_event: an immutable history of named "go back" / revision actions (actor, reason, from/to
--    status, time). Rows are never updated or deleted (enforced by a trigger as well as by the application).

ALTER TABLE estimate
    ADD COLUMN estimate_type VARCHAR(20) NOT NULL DEFAULT 'ORIGINAL';

ALTER TABLE estimate
    ADD COLUMN parent_estimate_id BIGINT NULL;

ALTER TABLE estimate
    ADD COLUMN revision_number INTEGER NOT NULL DEFAULT 0;

ALTER TABLE estimate
    ADD COLUMN revision_reason TEXT NULL;

ALTER TABLE estimate
    ADD CONSTRAINT fk_estimate_parent_estimate
        FOREIGN KEY (parent_estimate_id) REFERENCES estimate (id);

ALTER TABLE estimate
    ADD CONSTRAINT ck_estimate_type
        CHECK (estimate_type IN ('ORIGINAL', 'REVISION', 'SUPPLEMENTARY'));

CREATE INDEX idx_estimate_parent_estimate ON estimate (parent_estimate_id);

CREATE INDEX idx_estimate_job_card_type ON estimate (job_card_id, estimate_type);

-- At most one supplementary estimate per job card may be open (being prepared or waiting for the customer).
CREATE UNIQUE INDEX uk_estimate_one_open_supplementary
    ON estimate (job_card_id)
    WHERE estimate_type = 'SUPPLEMENTARY'
      AND status IN ('DRAFT', 'SENT_FOR_APPROVAL', 'WAITING_FOR_APPROVAL');

CREATE TABLE job_card_workflow_event
(
    id             BIGSERIAL PRIMARY KEY,
    job_card_id    BIGINT       NOT NULL,
    garage_id      BIGINT       NULL,
    action         VARCHAR(50)  NOT NULL,
    from_status    VARCHAR(30)  NULL,
    to_status      VARCHAR(30)  NULL,
    reason         TEXT         NULL,
    actor_user_id  BIGINT       NULL,
    actor_role     VARCHAR(50)  NULL,
    reference_type VARCHAR(30)  NULL,
    reference_id   BIGINT       NULL,
    created_at     TIMESTAMP    NOT NULL,
    updated_at     TIMESTAMP    NULL,

    CONSTRAINT fk_job_card_workflow_event_job_card
        FOREIGN KEY (job_card_id) REFERENCES job_card (id)
);

CREATE INDEX idx_job_card_workflow_event_job_card ON job_card_workflow_event (job_card_id, id);

CREATE OR REPLACE FUNCTION job_card_workflow_event_immutable() RETURNS trigger AS
$$
BEGIN
    RAISE EXCEPTION 'job_card_workflow_event rows are immutable history';
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_job_card_workflow_event_immutable
    BEFORE UPDATE OR DELETE ON job_card_workflow_event
    FOR EACH ROW EXECUTE FUNCTION job_card_workflow_event_immutable();
