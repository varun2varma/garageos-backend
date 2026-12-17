package com.garageos.modules.attendance.service;

import com.garageos.modules.attendance.dto.request.AttendanceCorrectionRequest;
import com.garageos.modules.attendance.dto.request.AttendanceRecordRequest;
import com.garageos.modules.attendance.dto.request.AttendanceSelfRequest;
import com.garageos.modules.attendance.dto.response.AttendanceListResponse;
import com.garageos.modules.attendance.dto.response.AttendanceResponse;
import com.garageos.modules.attendance.dto.response.AttendanceTodayResponse;
import com.garageos.modules.attendance.entity.EmployeeAttendance;
import com.garageos.modules.identity.security.principal.GarageUserPrincipal;

import java.time.LocalDate;
import java.util.List;

/** Basic attendance: presence at a garage, never productivity. */
public interface AttendanceService {

    AttendanceResponse checkIn(GarageUserPrincipal principal, AttendanceSelfRequest request);

    AttendanceResponse checkOut(GarageUserPrincipal principal, AttendanceSelfRequest request);

    AttendanceTodayResponse myToday(GarageUserPrincipal principal, Long garageId);

    AttendanceListResponse list(GarageUserPrincipal principal, Long garageId, boolean allGarages,
                                LocalDate date, LocalDate from, LocalDate to, Long userId);

    AttendanceResponse correct(GarageUserPrincipal principal, Long attendanceId, AttendanceCorrectionRequest request);

    AttendanceResponse record(GarageUserPrincipal principal, AttendanceRecordRequest request);

    /** Rows -> responses with names and correction markers (used by the people endpoints too). */
    List<AttendanceResponse> toResponses(List<EmployeeAttendance> rows);
}
