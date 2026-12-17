package com.garageos.modules.employee.dto.response;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * People overview for the garages in scope. A person is counted once in {@code headcount}; {@code byRole} counts a
 * person under every staff role they hold, so its values may add up to more than the headcount. "Today" is each
 * garage's own date ({@code date} is the first garage's).
 */
public record EmployeeSummaryResponse(
        List<Long> garageIds,
        LocalDate date,
        long headcount,
        Map<String, Long> byRole,
        long activeAssignments,
        long inProgressJobs,
        long workingNow,
        long completedToday,
        long tripsCompletedToday,
        long checkedInToday,
        long checkedInNow,
        long attendanceNotRecordedToday,
        List<WorkingNowResponse> workingNowPeople) {
}
