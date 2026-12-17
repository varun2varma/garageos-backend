package com.garageos.modules.attendance.mapper;

import com.garageos.core.util.ActualDuration;
import com.garageos.modules.attendance.dto.response.AttendanceResponse;
import com.garageos.modules.attendance.entity.EmployeeAttendance;
import com.garageos.modules.attendance.entity.EmployeeAttendanceEvent;

/** Hand-written: the response joins the row with names and its latest correction event. */
public final class AttendanceMapper {

    private AttendanceMapper() {
    }

    public static AttendanceResponse toResponse(
            EmployeeAttendance a, String garageName, String employeeName, EmployeeAttendanceEvent lastCorrection) {

        return new AttendanceResponse(
                a.getId(),
                a.getGarageId(),
                garageName,
                a.getUserId(),
                employeeName,
                a.getWorkDate(),
                a.getStatus() == null ? null : a.getStatus().name(),
                a.getSource() == null ? null : a.getSource().name(),
                a.getCheckInAt(),
                a.getCheckOutAt(),
                ActualDuration.hours(a.getCheckInAt(), a.getCheckOutAt()),
                a.getNotes(),
                lastCorrection != null,
                lastCorrection == null ? null : lastCorrection.getReason(),
                lastCorrection == null ? null : lastCorrection.getOccurredAt());
    }
}
