package com.garageos.modules.attendance.controller;

import com.garageos.core.api.response.ApiResponse;
import com.garageos.core.api.response.ApiResponseUtil;
import com.garageos.modules.attendance.dto.request.AttendanceCorrectionRequest;
import com.garageos.modules.attendance.dto.request.AttendanceRecordRequest;
import com.garageos.modules.attendance.dto.request.AttendanceSelfRequest;
import com.garageos.modules.attendance.dto.response.AttendanceListResponse;
import com.garageos.modules.attendance.dto.response.AttendanceResponse;
import com.garageos.modules.attendance.dto.response.AttendanceTodayResponse;
import com.garageos.modules.attendance.service.AttendanceService;
import com.garageos.modules.identity.security.principal.GarageUserPrincipal;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

/**
 * Basic attendance (presence, not productivity). Self check-in / check-out / today: any signed-in user, but the
 * service only allows an ACTIVE member of the garage. Listing, corrections and missing-day records: OWNER, MANAGER.
 */
@RestController
@RequestMapping("/api/v1/attendance")
@RequiredArgsConstructor
public class AttendanceController {

    private final AttendanceService attendanceService;

    @PostMapping("/check-in")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<AttendanceResponse>> checkIn(
            @AuthenticationPrincipal GarageUserPrincipal principal,
            @Valid @RequestBody(required = false) AttendanceSelfRequest request) {

        return ApiResponseUtil.success("Checked in.", attendanceService.checkIn(principal, request));
    }

    @PostMapping("/check-out")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<AttendanceResponse>> checkOut(
            @AuthenticationPrincipal GarageUserPrincipal principal,
            @Valid @RequestBody(required = false) AttendanceSelfRequest request) {

        return ApiResponseUtil.success("Checked out.", attendanceService.checkOut(principal, request));
    }

    @GetMapping("/me/today")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<AttendanceTodayResponse>> myToday(
            @AuthenticationPrincipal GarageUserPrincipal principal,
            @RequestParam(required = false) Long garageId) {

        return ApiResponseUtil.success("Today's attendance fetched.", attendanceService.myToday(principal, garageId));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('OWNER', 'MANAGER')")
    public ResponseEntity<ApiResponse<AttendanceListResponse>> list(
            @AuthenticationPrincipal GarageUserPrincipal principal,
            @RequestParam(required = false) Long garageId,
            @RequestParam(defaultValue = "false") boolean allGarages,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) Long userId) {

        return ApiResponseUtil.success("Attendance fetched.",
                attendanceService.list(principal, garageId, allGarages, date, from, to, userId));
    }

    @PostMapping("/{id}/correction")
    @PreAuthorize("hasAnyRole('OWNER', 'MANAGER')")
    public ResponseEntity<ApiResponse<AttendanceResponse>> correct(
            @AuthenticationPrincipal GarageUserPrincipal principal,
            @PathVariable Long id,
            @Valid @RequestBody AttendanceCorrectionRequest request) {

        return ApiResponseUtil.success("Attendance corrected.", attendanceService.correct(principal, id, request));
    }

    /** Records a day that has no row yet (e.g. the employee forgot to check in). Reason required. */
    @PostMapping("/record")
    @PreAuthorize("hasAnyRole('OWNER', 'MANAGER')")
    public ResponseEntity<ApiResponse<AttendanceResponse>> record(
            @AuthenticationPrincipal GarageUserPrincipal principal,
            @Valid @RequestBody AttendanceRecordRequest request) {

        return ApiResponseUtil.created("Attendance recorded.", attendanceService.record(principal, request));
    }
}
