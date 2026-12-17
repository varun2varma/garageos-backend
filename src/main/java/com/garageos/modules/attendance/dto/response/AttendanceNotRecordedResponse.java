package com.garageos.modules.attendance.dto.response;

import java.util.List;

/** An active member with no attendance row for the day (shown as "Not recorded", never as absent). */
public record AttendanceNotRecordedResponse(
        Long userId,
        String employeeName,
        List<String> roles,
        Long garageId,
        String garageName) {
}
