package com.garageos.modules.settlement.controller;

import com.garageos.core.api.response.ApiResponse;
import com.garageos.core.api.response.ApiResponseUtil;
import com.garageos.modules.identity.security.principal.GarageUserPrincipal;
import com.garageos.modules.settlement.entity.SettlementStatus;
import com.garageos.modules.settlement.service.PlatformSettlementService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import org.springframework.data.domain.Page;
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

/**
 * TEST-MODE platform settlement endpoints (no real money moves). New endpoints only; no existing route changes.
 * Off unless the server sets GARAGEST_SETTLEMENT_MODE=SIMULATED (then {@code GET .../status} says so and every other
 * route refuses with a clear message).
 */
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class PlatformSettlementController {

    private final PlatformSettlementService service;

    @GetMapping("/platform/settlements/status")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'OWNER')")
    public ResponseEntity<ApiResponse<PlatformSettlementService.Status>> status() {
        return ApiResponseUtil.success("Settlement status fetched.", service.status());
    }

    @GetMapping("/platform/settlements")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ResponseEntity<ApiResponse<Page<PlatformSettlementService.SettlementRow>>> list(
            @RequestParam(required = false) SettlementStatus status,
            @RequestParam(required = false) Long garageId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponseUtil.success("Settlements fetched.", service.listForPlatform(status, garageId, page, size));
    }

    @GetMapping("/platform/settlements/summary")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ResponseEntity<ApiResponse<PlatformSettlementService.Totals>> summary(
            @RequestParam(required = false) Long garageId) {
        return ApiResponseUtil.success("Settlement summary fetched.", service.totalsForPlatform(garageId));
    }

    @Getter
    @Setter
    public static class SimulateTransferRequest {
        /** The administrator's own current password: step-up for a payout action. */
        @NotBlank
        private String password;
    }

    @PostMapping("/platform/settlements/{id}/simulate-transfer")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ResponseEntity<ApiResponse<PlatformSettlementService.SettlementRow>> simulateTransfer(
            @AuthenticationPrincipal GarageUserPrincipal user,
            @PathVariable Long id,
            @Valid @RequestBody SimulateTransferRequest body) {
        return ApiResponseUtil.success("Simulated transfer recorded. No real money was moved.",
                service.simulateTransfer(id, body.getPassword(), user == null ? null : user.getId()));
    }

    @GetMapping("/owner/settlements")
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<ApiResponse<Page<PlatformSettlementService.SettlementRow>>> ownerList(
            @AuthenticationPrincipal GarageUserPrincipal user,
            @RequestParam(required = false) Long garageId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponseUtil.success("Settlements fetched.", service.listForOwner(user, garageId, page, size));
    }

    @GetMapping("/owner/settlements/summary")
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<ApiResponse<PlatformSettlementService.Totals>> ownerSummary(
            @AuthenticationPrincipal GarageUserPrincipal user,
            @RequestParam(required = false) Long garageId) {
        return ApiResponseUtil.success("Settlement summary fetched.", service.totalsForOwner(user, garageId));
    }
}
