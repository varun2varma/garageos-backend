package com.garageos.modules.inventory.controller;

import com.garageos.core.api.response.ApiResponse;
import com.garageos.core.api.response.ApiResponseUtil;
import com.garageos.modules.inventory.dto.response.ConsumptionReportResponse;
import com.garageos.modules.inventory.dto.response.ValuationReportResponse;
import com.garageos.modules.inventory.service.InventoryReportService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

/** Inventory reports for OWNER / MANAGER / INVENTORY_MANAGER; an OWNER may pass garageId or allGarages=true. */
@RestController
@RequestMapping("/api/v1/inventory/reports")
@RequiredArgsConstructor
public class InventoryReportController {

    private final InventoryReportService service;

    @GetMapping("/consumption")
    @PreAuthorize(InventoryRoles.OVERSIGHT)
    public ResponseEntity<ApiResponse<ConsumptionReportResponse>> consumption(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) Long garageId,
            @RequestParam(defaultValue = "false") boolean allGarages) {

        return ApiResponseUtil.success("Consumption report fetched successfully.",
                service.consumption(from, to, garageId, allGarages));
    }

    @GetMapping("/valuation")
    @PreAuthorize(InventoryRoles.OVERSIGHT)
    public ResponseEntity<ApiResponse<ValuationReportResponse>> valuation(
            @RequestParam(required = false) Long garageId,
            @RequestParam(defaultValue = "false") boolean allGarages) {

        return ApiResponseUtil.success("Valuation report fetched successfully.", service.valuation(garageId, allGarages));
    }
}
