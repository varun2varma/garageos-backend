package com.garageos.modules.employee.dto.response;

import java.time.LocalDateTime;
import java.util.List;

/** A person with work started and not finished: their most recently started assignment or trip. */
public record WorkingNowResponse(
        Long userId,
        String name,
        List<String> roles,
        Long garageId,
        Long jobCardId,
        String jobCardNumber,
        String vehicleRegistration,
        Long tripId,
        String tripType,
        LocalDateTime startedAt) {
}
