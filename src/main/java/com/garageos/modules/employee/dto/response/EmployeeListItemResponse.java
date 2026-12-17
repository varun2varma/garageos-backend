package com.garageos.modules.employee.dto.response;

import java.time.LocalDateTime;
import java.util.List;

/**
 * One employee row. {@code workStatus}: WORKING (an assignment or trip started and not finished), ASSIGNED (open
 * work not started), NO_OPEN_WORK. {@code attendanceToday}: CHECKED_IN, CHECKED_OUT, ABSENT or NOT_RECORDED.
 * Rows are ordered by name; there is no ranking.
 */
public record EmployeeListItemResponse(
        Long userId,
        String name,
        String employeeCode,
        List<String> roles,
        List<GarageRefResponse> garages,
        String workStatus,
        int openAssignments,
        int workingAssignments,
        int activeTrips,
        String attendanceToday,
        LocalDateTime checkedInAt,
        LocalDateTime checkedOutAt,
        WorkMetricsResponse period) {
}
