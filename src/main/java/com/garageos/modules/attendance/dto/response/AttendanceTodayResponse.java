package com.garageos.modules.attendance.dto.response;

import java.time.LocalDate;

/**
 * The caller's own attendance for today at one garage. {@code member} is false when the caller has no ACTIVE
 * membership there (no check-in possible). {@code record} is today's row, or yesterday's row if it is still open
 * (an overnight shift), or null.
 */
public record AttendanceTodayResponse(
        Long garageId,
        String garageName,
        LocalDate workDate,
        boolean member,
        boolean canCheckIn,
        boolean canCheckOut,
        AttendanceResponse record) {
}
