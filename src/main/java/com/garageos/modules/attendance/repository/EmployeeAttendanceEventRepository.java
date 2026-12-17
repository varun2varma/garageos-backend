package com.garageos.modules.attendance.repository;

import com.garageos.core.enums.attendance.AttendanceEventType;
import com.garageos.modules.attendance.entity.EmployeeAttendanceEvent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

/** Append-only: only save() and reads are used. */
public interface EmployeeAttendanceEventRepository extends JpaRepository<EmployeeAttendanceEvent, Long> {

    List<EmployeeAttendanceEvent> findByAttendanceIdInAndEventTypeOrderByOccurredAtAsc(
            Collection<Long> attendanceIds, AttendanceEventType eventType);
}
