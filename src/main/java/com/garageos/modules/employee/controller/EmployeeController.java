package com.garageos.modules.employee.controller;

import com.garageos.core.api.response.ApiResponse;
import com.garageos.core.api.response.ApiResponseUtil;
import com.garageos.modules.employee.dto.response.EmployeeActiveWorkResponse;
import com.garageos.modules.employee.dto.response.EmployeeListResponse;
import com.garageos.modules.employee.dto.response.EmployeeSummaryResponse;
import com.garageos.modules.employee.dto.response.EmployeeWorkSummaryResponse;
import com.garageos.modules.employee.service.EmployeeService;
import com.garageos.modules.identity.security.principal.GarageUserPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

/**
 * Employee Management Portal ("People") for OWNER and MANAGER. New, read-only endpoints. {@code garageId} /
 * {@code allGarages} follow the owner dashboard convention and are validated against the caller's memberships.
 */
@RestController
@RequestMapping("/api/v1/employees")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('OWNER', 'MANAGER')")
public class EmployeeController {

    private final EmployeeService employeeService;

    @GetMapping("/summary")
    public ResponseEntity<ApiResponse<EmployeeSummaryResponse>> summary(
            @AuthenticationPrincipal GarageUserPrincipal principal,
            @RequestParam(required = false) Long garageId,
            @RequestParam(defaultValue = "false") boolean allGarages) {

        return ApiResponseUtil.success("Employee summary fetched.",
                employeeService.summary(principal, garageId, allGarages));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<EmployeeListResponse>> list(
            @AuthenticationPrincipal GarageUserPrincipal principal,
            @RequestParam(required = false) Long garageId,
            @RequestParam(defaultValue = "false") boolean allGarages,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String role) {

        return ApiResponseUtil.success("Employees fetched.",
                employeeService.list(principal, garageId, allGarages, from, to, role));
    }

    @GetMapping("/{userId}/work-summary")
    public ResponseEntity<ApiResponse<EmployeeWorkSummaryResponse>> workSummary(
            @AuthenticationPrincipal GarageUserPrincipal principal,
            @PathVariable Long userId,
            @RequestParam(required = false) Long garageId,
            @RequestParam(defaultValue = "false") boolean allGarages,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {

        return ApiResponseUtil.success("Employee work summary fetched.",
                employeeService.workSummary(principal, userId, garageId, allGarages, from, to));
    }

    @GetMapping("/{userId}/active-work")
    public ResponseEntity<ApiResponse<EmployeeActiveWorkResponse>> activeWork(
            @AuthenticationPrincipal GarageUserPrincipal principal,
            @PathVariable Long userId,
            @RequestParam(required = false) Long garageId,
            @RequestParam(defaultValue = "false") boolean allGarages) {

        return ApiResponseUtil.success("Employee active work fetched.",
                employeeService.activeWork(principal, userId, garageId, allGarages));
    }
}
