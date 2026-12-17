package com.garageos.modules.inventory.controller;

import com.garageos.core.api.response.ApiResponse;
import com.garageos.core.api.response.ApiResponseUtil;
import com.garageos.modules.inventory.dto.request.JobUsageRequest;
import com.garageos.modules.inventory.dto.request.JobUsageReturnRequest;
import com.garageos.modules.inventory.dto.response.JobUsageResponse;
import com.garageos.modules.inventory.dto.response.OutstandingUsageResponse;
import com.garageos.modules.inventory.service.InventoryJobUsageService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Parts used on job cards. Anyone working a job (TECHNICIAN, MANAGER, SERVICE_ADVISOR, INVENTORY_MANAGER, OWNER)
 * may record and return; the service checks the job card belongs to the caller's garage.
 */
@RestController
@RequestMapping("/api/v1/inventory/job-usage")
@RequiredArgsConstructor
public class InventoryJobUsageController {

    private final InventoryJobUsageService service;

    @PostMapping
    @PreAuthorize(InventoryRoles.USAGE)
    public ResponseEntity<ApiResponse<JobUsageResponse>> record(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody JobUsageRequest request) {

        return ApiResponseUtil.created("Part recorded on the job.", service.record(request, idempotencyKey));
    }

    @PostMapping("/{id}/return")
    @PreAuthorize(InventoryRoles.USAGE)
    public ResponseEntity<ApiResponse<JobUsageResponse>> returnUsage(
            @PathVariable Long id,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody JobUsageReturnRequest request) {

        return ApiResponseUtil.success("Return recorded.", service.returnUsage(id, request, idempotencyKey));
    }

    @GetMapping
    @PreAuthorize(InventoryRoles.USAGE)
    public ResponseEntity<ApiResponse<List<JobUsageResponse>>> list(
            @RequestParam(required = false) Long jobCardId,
            @RequestParam(required = false) String jobCardNumber,
            @RequestParam(required = false) Long itemId) {

        return ApiResponseUtil.success("Parts used fetched successfully.",
                service.list(jobCardId, jobCardNumber, itemId));
    }

    /** Every part currently in progress on any job (overview); OWNER may pass garageId or allGarages=true. */
    @GetMapping("/in-progress")
    @PreAuthorize(InventoryRoles.OVERSIGHT)
    public ResponseEntity<ApiResponse<List<JobUsageResponse>>> inProgress(
            @RequestParam(required = false) Long garageId,
            @RequestParam(defaultValue = "false") boolean allGarages) {

        return ApiResponseUtil.success("Parts in progress fetched successfully.",
                service.inProgress(garageId, allGarages));
    }

    /** Parts still in progress on a job (for a warning before closing / cancelling it; nothing is changed). */
    @GetMapping("/outstanding")
    @PreAuthorize(InventoryRoles.USAGE)
    public ResponseEntity<ApiResponse<OutstandingUsageResponse>> outstanding(
            @RequestParam(required = false) Long jobCardId,
            @RequestParam(required = false) String jobCardNumber) {

        return ApiResponseUtil.success("Outstanding parts fetched successfully.",
                service.outstanding(jobCardId, jobCardNumber));
    }
}
