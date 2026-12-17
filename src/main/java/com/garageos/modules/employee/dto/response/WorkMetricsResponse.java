package com.garageos.modules.employee.dto.response;

/**
 * Period work metrics for one employee, derived only from job_assignments and navigation trips. Every hour / minute
 * figure is null when nothing was recorded (never 0 in place of "not recorded").
 *
 * <ul>
 *   <li>assignedCount / acceptedCount / completedCount: assignments assigned / accepted / completed in the period.</li>
 *   <li>estimatedHoursCompleted: sum of estimated hours over the completed assignments that have an estimate.</li>
 *   <li>actualHoursRecorded: sum of the stored actual-hours column (rarely recorded; the server no longer accepts
 *       typed hours), over the completed assignments that have one.</li>
 *   <li>elapsedHoursCompleted: start-to-completion wall-clock time of the completed assignments. Elapsed time, not
 *       working time (the domain has no pause/resume).</li>
 *   <li>comparable*: only completed assignments that have both an estimate and an elapsed time.</li>
 *   <li>averageAcceptanceDelayMinutes: assigned-to-accepted, over assignments accepted in the period.</li>
 *   <li>trips*: driver trips created / completed in the period; tripElapsedHours = start to completion.</li>
 * </ul>
 */
public record WorkMetricsResponse(
        int assignedCount,
        int acceptedCount,
        int completedCount,
        Double estimatedHoursCompleted,
        int completedWithEstimate,
        Double actualHoursRecorded,
        int completedWithActualRecorded,
        Double elapsedHoursCompleted,
        int completedWithElapsed,
        Double comparableEstimatedHours,
        Double comparableElapsedHours,
        int comparableCount,
        Long averageAcceptanceDelayMinutes,
        int acceptedWithDelay,
        int tripsAssigned,
        int tripsCompleted,
        Double tripElapsedHours) {
}
