package com.garageos.modules.serviceworkflow.controller;

import com.garageos.core.api.response.ApiResponse;
import com.garageos.core.api.response.ApiResponseUtil;
import com.garageos.modules.jobcard.dto.response.JobCardWorkflowEventResponse;
import com.garageos.modules.serviceworkflow.dto.request.RecordFindingRequest;
import com.garageos.modules.serviceworkflow.dto.request.RevisionActionRequest;
import com.garageos.modules.serviceworkflow.dto.response.RecordFindingResponse;
import com.garageos.modules.serviceworkflow.dto.response.RevisionActionResponse;
import com.garageos.modules.serviceworkflow.service.JobRevisionService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Named job-card revision actions (V97). No generic status edit exists: each action has a reason, validates the
 * current stage and records an immutable event. Roles are also enforced in the service.
 */
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class JobRevisionController {

    private static final String REVISION_ROLES = "hasAnyRole('MANAGER', 'SERVICE_ADVISOR', 'OWNER')";

    private final JobRevisionService revisionService;

    @PostMapping("/jobcards/{jobCardId}/findings")
    @PreAuthorize(REVISION_ROLES)
    public ResponseEntity<ApiResponse<RecordFindingResponse>> recordFinding(
            @PathVariable Long jobCardId,
            @Valid @RequestBody RecordFindingRequest request) {

        return ApiResponseUtil.created(
                "Finding recorded successfully.",
                revisionService.recordFinding(jobCardId, request));
    }

    @PostMapping("/workflow/{jobCardNumber}/request-reinspection")
    @PreAuthorize(REVISION_ROLES)
    public ResponseEntity<ApiResponse<RevisionActionResponse>> requestReinspection(
            @PathVariable String jobCardNumber,
            @Valid @RequestBody RevisionActionRequest request) {

        return ApiResponseUtil.success(
                "Re-inspection requested.",
                revisionService.requestReinspection(jobCardNumber, request));
    }

    @PostMapping("/workflow/{jobCardNumber}/return-to-repair")
    @PreAuthorize(REVISION_ROLES)
    public ResponseEntity<ApiResponse<RevisionActionResponse>> returnToRepair(
            @PathVariable String jobCardNumber,
            @Valid @RequestBody RevisionActionRequest request) {

        return ApiResponseUtil.success(
                "Job returned to repair.",
                revisionService.returnToRepair(jobCardNumber, request));
    }

    @PostMapping("/workflow/{jobCardNumber}/request-estimate-revision")
    @PreAuthorize(REVISION_ROLES)
    public ResponseEntity<ApiResponse<RevisionActionResponse>> requestEstimateRevision(
            @PathVariable String jobCardNumber,
            @Valid @RequestBody RevisionActionRequest request) {

        return ApiResponseUtil.success(
                "Estimate revision created.",
                revisionService.requestEstimateRevision(jobCardNumber, request));
    }

    @GetMapping("/workflow/{jobCardNumber}/events")
    @PreAuthorize(REVISION_ROLES + " or hasAnyRole('TECHNICIAN', 'ACCOUNTANT')")
    public ResponseEntity<ApiResponse<List<JobCardWorkflowEventResponse>>> getEvents(
            @PathVariable String jobCardNumber) {

        return ApiResponseUtil.success(
                "Workflow events fetched successfully.",
                revisionService.getEvents(jobCardNumber));
    }
}
