package com.garageos.modules.inventory.controller;

import com.garageos.core.api.response.ApiResponse;
import com.garageos.core.api.response.ApiResponseUtil;
import com.garageos.core.enums.inventory.ReceiptStatus;
import com.garageos.modules.inventory.dto.request.CreateReceiptRequest;
import com.garageos.modules.inventory.dto.response.ReceiptResponse;
import com.garageos.modules.inventory.service.InventoryReceiptService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

/** Stock-in receipts: INVENTORY_MANAGER drafts and posts; OWNER / MANAGER read. */
@RestController
@RequestMapping("/api/v1/inventory/receipts")
@RequiredArgsConstructor
public class InventoryReceiptController {

    private final InventoryReceiptService service;

    @PostMapping
    @PreAuthorize(InventoryRoles.WRITE)
    public ResponseEntity<ApiResponse<ReceiptResponse>> create(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody CreateReceiptRequest request) {

        return ApiResponseUtil.created("Receipt saved successfully.", service.create(request, idempotencyKey));
    }

    @PostMapping("/{id}/post")
    @PreAuthorize(InventoryRoles.WRITE)
    public ResponseEntity<ApiResponse<ReceiptResponse>> post(@PathVariable Long id) {
        return ApiResponseUtil.success("Receipt posted successfully.", service.post(id));
    }

    @GetMapping
    @PreAuthorize(InventoryRoles.OVERSIGHT)
    public ResponseEntity<ApiResponse<Page<ReceiptResponse>>> list(
            @RequestParam(required = false) ReceiptStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {

        return ApiResponseUtil.success("Receipts fetched successfully.", service.list(status, page, size));
    }

    @GetMapping("/{id}")
    @PreAuthorize(InventoryRoles.OVERSIGHT)
    public ResponseEntity<ApiResponse<ReceiptResponse>> get(@PathVariable Long id) {
        return ApiResponseUtil.success("Receipt fetched successfully.", service.get(id));
    }
}
