-- V95: append-only history of every attendance change (CHECK_IN, CHECK_OUT, CORRECTION).
--
-- Corrections by an OWNER or MANAGER are recorded here with who made them, the reason, and the values before and
-- after, instead of in audit_event. Rows are never updated or deleted: a trigger refuses both.

CREATE TABLE employee_attendance_event (
    id                     BIGSERIAL PRIMARY KEY,
    attendance_id          BIGINT       NOT NULL,
    garage_id              BIGINT       NOT NULL,
    user_id                BIGINT       NOT NULL,
    event_type             VARCHAR(20)  NOT NULL,
    recorded_by            BIGINT       NOT NULL,
    reason                 VARCHAR(500),
    previous_status        VARCHAR(20),
    previous_check_in_at   TIMESTAMP,
    previous_check_out_at  TIMESTAMP,
    new_status             VARCHAR(20)  NOT NULL,
    new_check_in_at        TIMESTAMP,
    new_check_out_at       TIMESTAMP,
    occurred_at            TIMESTAMP    NOT NULL,
    created_at             TIMESTAMP    NOT NULL,
    updated_at             TIMESTAMP,
    CONSTRAINT fk_employee_attendance_event_attendance FOREIGN KEY (attendance_id) REFERENCES employee_attendance (id),
    CONSTRAINT fk_employee_attendance_event_recorded_by FOREIGN KEY (recorded_by) REFERENCES users (id),
    CONSTRAINT ck_employee_attendance_event_type CHECK (event_type IN ('CHECK_IN', 'CHECK_OUT', 'CORRECTION')),
    CONSTRAINT ck_employee_attendance_event_reason CHECK (
        event_type <> 'CORRECTION' OR (reason IS NOT NULL AND length(trim(reason)) > 0))
);

CREATE INDEX idx_employee_attendance_event_attendance ON employee_attendance_event (attendance_id, occurred_at);
CREATE INDEX idx_employee_attendance_event_garage ON employee_attendance_event (garage_id, occurred_at);

CREATE OR REPLACE FUNCTION employee_attendance_event_append_only() RETURNS trigger AS $$
BEGIN
    RAISE EXCEPTION 'employee_attendance_event is append-only';
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_employee_attendance_event_append_only
    BEFORE UPDATE OR DELETE ON employee_attendance_event
    FOR EACH ROW EXECUTE PROCEDURE employee_attendance_event_append_only();
