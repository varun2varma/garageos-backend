package com.garageos.modules.attendance.dto.response;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * One attendance row. {@code presenceHours} is check-in to check-out (null while still checked in or when absent):
 * presence at the garage, not productivity.
 */
public record AttendanceResponse(
        Long id,
        Long garageId,
        String garageName,
        Long userId,
        String employeeName,
        LocalDate workDate,
        String status,
        String source,
        LocalDateTime checkInAt,
        LocalDateTime checkOutAt,
        Double presenceHours,
        String notes,
        boolean corrected,
        String lastCorrectionReason,
        LocalDateTime lastCorrectedAt) {
}
