package com.garageos.modules.inventory.controller;

import com.garageos.core.api.response.ApiResponse;
import com.garageos.core.api.response.ApiResponseUtil;
import com.garageos.modules.inventory.dto.request.SupplierRequest;
import com.garageos.modules.inventory.dto.response.SupplierResponse;
import com.garageos.modules.inventory.service.InventorySupplierService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Parts suppliers: INVENTORY_MANAGER writes; OWNER / MANAGER read. Garage-scoped in the service. */
@RestController
@RequestMapping("/api/v1/inventory/suppliers")
@RequiredArgsConstructor
public class InventorySupplierController {

    private final InventorySupplierService service;

    @GetMapping
    @PreAuthorize(InventoryRoles.OVERSIGHT)
    public ResponseEntity<ApiResponse<List<SupplierResponse>>> list(
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "false") boolean includeInactive) {

        return ApiResponseUtil.success("Suppliers fetched successfully.", service.list(search, includeInactive));
    }

    @GetMapping("/{id}")
    @PreAuthorize(InventoryRoles.OVERSIGHT)
    public ResponseEntity<ApiResponse<SupplierResponse>> get(@PathVariable Long id) {
        return ApiResponseUtil.success("Supplier fetched successfully.", service.get(id));
    }

    @PostMapping
    @PreAuthorize(InventoryRoles.WRITE)
    public ResponseEntity<ApiResponse<SupplierResponse>> create(@Valid @RequestBody SupplierRequest request) {
        return ApiResponseUtil.created("Supplier created successfully.", service.create(request));
    }

    @PutMapping("/{id}")
    @PreAuthorize(InventoryRoles.WRITE)
    public ResponseEntity<ApiResponse<SupplierResponse>> update(
            @PathVariable Long id, @Valid @RequestBody SupplierRequest request) {

        return ApiResponseUtil.success("Supplier updated successfully.", service.update(id, request));
    }
}
