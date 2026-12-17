package com.garageos.modules.employee.dto.response;

import com.garageos.modules.attendance.dto.response.AttendanceResponse;

import java.util.List;

/** Open assignments, active trips and today's attendance (one row per garage that has one) of one employee. */
public record EmployeeActiveWorkResponse(
        EmployeeIdentityResponse employee,
        List<AssignmentWorkRowResponse> assignments,
        List<TripWorkRowResponse> trips,
        List<AttendanceResponse> attendanceToday) {
}
