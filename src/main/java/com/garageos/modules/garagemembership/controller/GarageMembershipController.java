package com.garageos.modules.garagemembership.controller;

import com.garageos.core.api.response.ApiResponse;
import com.garageos.core.api.response.ApiResponseUtil;
import com.garageos.core.exception.ResourceNotFoundException;
import com.garageos.modules.garagemembership.dto.request.ApproveGarageMembershipRequest;
import com.garageos.modules.garagemembership.dto.request.JoinGarageRequest;
import com.garageos.modules.garagemembership.dto.response.GarageMembershipResponse;
import com.garageos.modules.garagemembership.repository.GarageMembershipRepository;
import com.garageos.modules.garagemembership.service.GarageMembershipService;
import com.garageos.modules.identity.security.principal.GarageUserPrincipal;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/garage-memberships")
@RequiredArgsConstructor
public class GarageMembershipController {

    private final GarageMembershipService service;

    private final GarageMembershipRepository membershipRepository;

    /**
     * The current user's own ACTIVE memberships - drives a multi-garage Owner's garage switcher.
     * With {@code includePending=true} the caller's PENDING join requests are included too, so the app can route a
     * staff applicant who is still waiting for approval to the pending screen instead of treating them as a customer.
     * The default (false) keeps the original ACTIVE-only response for every existing caller.
     */
    @GetMapping("/my")
    public ResponseEntity<ApiResponse<List<GarageMembershipResponse>>> getMyMemberships(
            @AuthenticationPrincipal GarageUserPrincipal principal,
            @RequestParam(defaultValue = "false") boolean includePending) {

        return ApiResponseUtil.success(
                "Memberships fetched successfully.",
                service.getMyMemberships(principal.getId(), includePending)
        );
    }

    @PostMapping("/join")
    public ResponseEntity<ApiResponse<GarageMembershipResponse>> joinGarage(
            @AuthenticationPrincipal GarageUserPrincipal principal,
            @Valid @RequestBody JoinGarageRequest request) {

        return ApiResponseUtil.success(
                "Garage join request submitted successfully.",
                service.joinGarage(
                        principal.getId(),
                        request
                )
        );
    }

    @GetMapping("/pending")
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<ApiResponse<List<GarageMembershipResponse>>> getPendingMemberships(
            @AuthenticationPrincipal GarageUserPrincipal principal,
            @RequestParam(required = false) Long garageId) {

        return ApiResponseUtil.success(
                "Pending memberships fetched successfully.",
                service.getPendingMemberships(
                        resolveGarageId(principal, garageId)
                )
        );
    }

    /**
     * garageId is optional and, when supplied, only honored for a caller
     * with an ACTIVE membership in that garage (a multi-garage Owner
     * viewing a garage other than their token's own) - mirrors
     * DashboardController's same pattern.
     */
    @GetMapping("/employees")
    public ResponseEntity<ApiResponse<List<GarageMembershipResponse>>>
    getEmployees(
            @AuthenticationPrincipal
            GarageUserPrincipal principal,
            @RequestParam(required = false)
            Long garageId) {

        Long effectiveGarageId = resolveGarageId(principal, garageId);

        return ApiResponseUtil.success(
                "Employees fetched successfully.",
                service.getEmployees(
                        effectiveGarageId
                )
        );
    }

    private Long resolveGarageId(GarageUserPrincipal principal, Long requestedGarageId) {

        if (requestedGarageId == null) {
            return principal.getGarageId();
        }

        // Membership model: the account's own garage, plus an OWNER's ACTIVE garages. Never another tenant's.
        boolean hasMembership = com.garageos.core.security.GarageScope.isMemberOfGarage(
                new com.garageos.core.security.GarageScope(membershipRepository), principal, requestedGarageId);

        if (!hasMembership) {
            throw new ResourceNotFoundException("Garage not found with id : " + requestedGarageId);
        }

        return requestedGarageId;
    }

    @PutMapping("/{membershipId}/approve")
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<ApiResponse<GarageMembershipResponse>> approveMembership(
            @AuthenticationPrincipal GarageUserPrincipal principal,
            @PathVariable Long membershipId,
            @Valid @RequestBody ApproveGarageMembershipRequest request) {

        return ApiResponseUtil.success(
                "Employee approved successfully.",
                service.approveMembership(
                        membershipId,
                        principal.getId(),
                        request
                )
        );
    }

    @PutMapping("/{membershipId}/reject")
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<ApiResponse<GarageMembershipResponse>> rejectMembership(
            @PathVariable Long membershipId,
            @RequestParam String remarks) {

        return ApiResponseUtil.success(
                "Employee rejected successfully.",
                service.rejectMembership(
                        membershipId,
                        remarks
                )
        );
    }

    @DeleteMapping("/{membershipId}")
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<ApiResponse<Void>> removeMembership(
            @PathVariable Long membershipId) {

        service.removeMembership(membershipId);

        return ApiResponseUtil.success(
                "Employee removed successfully.",
                null
        );
    }

}