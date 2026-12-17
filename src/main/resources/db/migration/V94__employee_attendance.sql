-- V94: basic employee attendance (presence, not productivity).
--
-- One row per garage, employee and work date (the date in the garage's own time zone). An employee with an ACTIVE
-- garage membership checks in and out themselves (source SELF); an OWNER or MANAGER may correct a row or record a
-- missing one (source MANAGER), always with a reason that is kept in employee_attendance_event (V95).
--
-- status: CHECKED_IN (in, not yet out), CHECKED_OUT (in and out), ABSENT (set by a manager; no times).
-- Timestamps follow the existing convention of this schema: TIMESTAMP without time zone, written in the server's zone.

CREATE TABLE employee_attendance (
    id            BIGSERIAL PRIMARY KEY,
    garage_id     BIGINT       NOT NULL,
    user_id       BIGINT       NOT NULL,
    work_date     DATE         NOT NULL,
    check_in_at   TIMESTAMP,
    check_out_at  TIMESTAMP,
    status        VARCHAR(20)  NOT NULL,
    source        VARCHAR(20)  NOT NULL,
    notes         VARCHAR(500),
    created_at    TIMESTAMP    NOT NULL,
    updated_at    TIMESTAMP,
    CONSTRAINT fk_employee_attendance_garage FOREIGN KEY (garage_id) REFERENCES garage (id),
    CONSTRAINT fk_employee_attendance_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT uq_employee_attendance_garage_user_date UNIQUE (garage_id, user_id, work_date),
    CONSTRAINT ck_employee_attendance_status CHECK (status IN ('CHECKED_IN', 'CHECKED_OUT', 'ABSENT')),
    CONSTRAINT ck_employee_attendance_source CHECK (source IN ('SELF', 'MANAGER')),
    CONSTRAINT ck_employee_attendance_times CHECK (
        (status = 'ABSENT' AND check_in_at IS NULL AND check_out_at IS NULL)
        OR (status = 'CHECKED_IN' AND check_in_at IS NOT NULL AND check_out_at IS NULL)
        OR (status = 'CHECKED_OUT' AND check_in_at IS NOT NULL AND check_out_at IS NOT NULL
            AND check_out_at >= check_in_at))
);

CREATE INDEX idx_employee_attendance_garage_date ON employee_attendance (garage_id, work_date);
CREATE INDEX idx_employee_attendance_user_date ON employee_attendance (user_id, work_date);
