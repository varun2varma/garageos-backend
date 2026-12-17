package com.garageos.modules.employee.dto.response;

import java.time.LocalDateTime;

/**
 * One job assignment as the people portal shows it. {@code actualHours} is the stored column (null = not recorded);
 * {@code elapsedHours} is start-to-completion; {@code elapsedSoFarMinutes} is start-to-now for work still in progress.
 * Both elapsed figures are wall-clock time, not working time.
 */
public record AssignmentWorkRowResponse(
        Long assignmentId,
        Long garageId,
        String garageName,
        Long jobCardId,
        String jobCardNumber,
        String vehicleRegistration,
        String assignmentType,
        String status,
        LocalDateTime assignedAt,
        LocalDateTime acceptedAt,
        LocalDateTime startedAt,
        LocalDateTime completedAt,
        Double estimatedHours,
        Double actualHours,
        Double elapsedHours,
        Long elapsedSoFarMinutes,
        Long acceptanceDelayMinutes) {
}
