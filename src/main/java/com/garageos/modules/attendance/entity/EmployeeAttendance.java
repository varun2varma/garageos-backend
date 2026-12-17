package com.garageos.modules.attendance.entity;

import com.garageos.core.audit.BaseEntity;
import com.garageos.core.enums.attendance.AttendanceSource;
import com.garageos.core.enums.attendance.AttendanceStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.FieldDefaults;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * One employee's presence at one garage on one work date (V94). Presence only: it says when someone was at the
 * garage, never how productive they were. Unique per (garage, user, work date).
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "employee_attendance")
@FieldDefaults(level = AccessLevel.PRIVATE)
public class EmployeeAttendance extends BaseEntity {

    @Column(name = "garage_id", nullable = false)
    Long garageId;

    @Column(name = "user_id", nullable = false)
    Long userId;

    /** The date in the garage's own time zone. */
    @Column(name = "work_date", nullable = false)
    LocalDate workDate;

    @Column(name = "check_in_at")
    LocalDateTime checkInAt;

    @Column(name = "check_out_at")
    LocalDateTime checkOutAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    AttendanceStatus status;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    AttendanceSource source;

    @Column(length = 500)
    String notes;
}
