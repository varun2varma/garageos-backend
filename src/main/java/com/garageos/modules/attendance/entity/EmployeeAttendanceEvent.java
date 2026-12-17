package com.garageos.modules.attendance.entity;

import com.garageos.core.audit.BaseEntity;
import com.garageos.core.enums.attendance.AttendanceEventType;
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
import org.hibernate.annotations.Immutable;

import java.time.LocalDateTime;

/**
 * Append-only history of an attendance row (V95): every check-in, check-out and owner/manager correction, with who
 * recorded it, the reason (required for a correction) and the values before and after. Never updated or deleted
 * (Hibernate treats it as immutable and a database trigger refuses UPDATE/DELETE).
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Immutable
@Table(name = "employee_attendance_event")
@FieldDefaults(level = AccessLevel.PRIVATE)
public class EmployeeAttendanceEvent extends BaseEntity {

    @Column(name = "attendance_id", nullable = false)
    Long attendanceId;

    @Column(name = "garage_id", nullable = false)
    Long garageId;

    @Column(name = "user_id", nullable = false)
    Long userId;

    @Enumerated(EnumType.STRING)
    @Column(name = "event_type", nullable = false, length = 20)
    AttendanceEventType eventType;

    @Column(name = "recorded_by", nullable = false)
    Long recordedBy;

    @Column(length = 500)
    String reason;

    @Enumerated(EnumType.STRING)
    @Column(name = "previous_status", length = 20)
    AttendanceStatus previousStatus;

    @Column(name = "previous_check_in_at")
    LocalDateTime previousCheckInAt;

    @Column(name = "previous_check_out_at")
    LocalDateTime previousCheckOutAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "new_status", nullable = false, length = 20)
    AttendanceStatus newStatus;

    @Column(name = "new_check_in_at")
    LocalDateTime newCheckInAt;

    @Column(name = "new_check_out_at")
    LocalDateTime newCheckOutAt;

    @Column(name = "occurred_at", nullable = false)
    LocalDateTime occurredAt;
}
