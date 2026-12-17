package com.garageos.modules.attendance.dto.response;

import java.time.LocalDate;
import java.util.List;

/** {@code notRecorded} is filled only for a single day (from == to). */
public record AttendanceListResponse(
        List<Long> garageIds,
        LocalDate from,
        LocalDate to,
        List<AttendanceResponse> records,
        List<AttendanceNotRecordedResponse> notRecorded) {
}
