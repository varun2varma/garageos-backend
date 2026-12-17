-- Quality-check attempt history (approved by the owner, 2026-12-17).
--
-- quality_check keeps one CURRENT row per job card (unchanged, every existing caller reads it). Every pass / fail
-- now also appends an immutable quality_check_attempt row, so restarting QC after a failed attempt never loses the
-- failed attempt's inspector, remarks or time.

CREATE TABLE quality_check_attempt
(
    id                   BIGSERIAL PRIMARY KEY,
    job_card_id          BIGINT        NOT NULL,
    quality_check_id     BIGINT        NULL,
    attempt_number       INTEGER       NOT NULL,
    result               VARCHAR(20)   NOT NULL,
    inspected_by         VARCHAR(100)  NULL,
    inspected_by_user_id BIGINT        NULL,
    remarks              TEXT          NULL,
    inspected_at         TIMESTAMP     NOT NULL,
    created_at           TIMESTAMP     NOT NULL,
    updated_at           TIMESTAMP     NULL,

    CONSTRAINT fk_quality_check_attempt_job_card
        FOREIGN KEY (job_card_id) REFERENCES job_card (id),
    CONSTRAINT fk_quality_check_attempt_quality_check
        FOREIGN KEY (quality_check_id) REFERENCES quality_check (id),
    CONSTRAINT ck_quality_check_attempt_result
        CHECK (result IN ('PASSED', 'FAILED')),
    CONSTRAINT uk_quality_check_attempt_number
        UNIQUE (job_card_id, attempt_number)
);

CREATE INDEX idx_quality_check_attempt_job_card ON quality_check_attempt (job_card_id, attempt_number);

CREATE OR REPLACE FUNCTION quality_check_attempt_append_only() RETURNS trigger AS
$$
BEGIN
    RAISE EXCEPTION 'quality_check_attempt is append-only';
END;
$$ LANGUAGE plpgsql;

-- Existing decided checks become attempt 1, so history starts complete.
INSERT INTO quality_check_attempt
    (job_card_id, quality_check_id, attempt_number, result, inspected_by, inspected_by_user_id, remarks,
     inspected_at, created_at, updated_at)
SELECT qc.job_card_id,
       qc.id,
       1,
       qc.status,
       qc.inspected_by,
       qc.inspected_by_user_id,
       qc.remarks,
       COALESCE(qc.inspected_at, qc.updated_at, qc.created_at),
       COALESCE(qc.inspected_at, qc.updated_at, qc.created_at),
       NULL
FROM quality_check qc
WHERE qc.status IN ('PASSED', 'FAILED');

CREATE TRIGGER trg_quality_check_attempt_append_only
    BEFORE UPDATE OR DELETE ON quality_check_attempt
    FOR EACH ROW EXECUTE FUNCTION quality_check_attempt_append_only();
