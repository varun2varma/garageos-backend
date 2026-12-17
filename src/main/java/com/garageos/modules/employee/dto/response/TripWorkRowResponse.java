package com.garageos.modules.employee.dto.response;

import java.time.LocalDateTime;

/** One driver trip. {@code assignedAt} is when the trip was created; elapsed figures are wall-clock time. */
public record TripWorkRowResponse(
        Long tripId,
        Long garageId,
        String garageName,
        String tripType,
        String status,
        LocalDateTime assignedAt,
        LocalDateTime acceptedAt,
        LocalDateTime startedAt,
        LocalDateTime completedAt,
        Double elapsedHours,
        Long elapsedSoFarMinutes,
        Long acceptanceDelayMinutes) {
}
