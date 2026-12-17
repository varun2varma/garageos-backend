package com.garageos.modules.employee.dto.response;

import com.garageos.modules.attendance.dto.response.AttendanceResponse;

import java.time.LocalDate;
import java.util.List;

public record EmployeeWorkSummaryResponse(
        EmployeeIdentityResponse employee,
        List<Long> garageIds,
        LocalDate from,
        LocalDate to,
        WorkMetricsResponse metrics,
        List<AssignmentWorkRowResponse> assignments,
        List<TripWorkRowResponse> trips,
        List<AttendanceResponse> attendance) {
}
