package com.garageos.modules.inventory.controller;

import com.garageos.core.api.response.ApiResponse;
import com.garageos.core.api.response.ApiResponseUtil;
import com.garageos.core.enums.inventory.StockMovementType;
import com.garageos.modules.inventory.dto.request.BarcodeRequest;
import com.garageos.modules.inventory.dto.request.CreateInventoryItemRequest;
import com.garageos.modules.inventory.dto.request.StockMovementRequest;
import com.garageos.modules.inventory.dto.request.UpdateInventoryItemRequest;
import com.garageos.modules.inventory.dto.response.InventoryItemResponse;
import com.garageos.modules.inventory.dto.response.InventorySummaryResponse;
import com.garageos.modules.inventory.dto.response.StockMovementResponse;
import com.garageos.modules.inventory.service.InventoryService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.time.Duration;
import java.util.List;

/**
 * Inventory APIs. Only INVENTORY_MANAGER may change stock or the catalogue;
 * OWNER and MANAGER get read-only oversight; TECHNICIAN / SERVICE_ADVISOR
 * may look parts up; ACCOUNTANT / CASHIER may only scan (resolve, photo,
 * barcode image). Garage isolation is enforced in the service.
 */
@RestController
@RequestMapping("/api/v1/inventory")
@RequiredArgsConstructor
public class InventoryController {

    private static final String WRITE_ROLES = InventoryRoles.WRITE;

    private static final String OVERSIGHT_ROLES = InventoryRoles.OVERSIGHT;

    private static final String LOOKUP_ROLES = InventoryRoles.LOOKUP;

    private final InventoryService service;

    @PostMapping("/items")
    @PreAuthorize(WRITE_ROLES)
    public ResponseEntity<ApiResponse<InventoryItemResponse>> createItem(
            @Valid @RequestBody CreateInventoryItemRequest request) {

        return ApiResponseUtil.created("Part created successfully.", service.createItem(request));
    }

    @PutMapping("/items/{id}")
    @PreAuthorize(WRITE_ROLES)
    public ResponseEntity<ApiResponse<InventoryItemResponse>> updateItem(
            @PathVariable Long id,
            @Valid @RequestBody UpdateInventoryItemRequest request) {

        return ApiResponseUtil.success("Part updated successfully.", service.updateItem(id, request));
    }

    @GetMapping("/items")
    @PreAuthorize(LOOKUP_ROLES)
    public ResponseEntity<ApiResponse<Page<InventoryItemResponse>>> listItems(
            @RequestParam(required = false) Long garageId,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "ALL") String filter,
            @RequestParam(defaultValue = "false") boolean includeInactive,
            @RequestParam(required = false) Long supplierId,
            @RequestParam(required = false) String category,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {

        return ApiResponseUtil.success(
                "Parts fetched successfully.",
                service.listItems(garageId, search, filter, includeInactive, supplierId, category, page, size));
    }

    @GetMapping("/items/{id}")
    @PreAuthorize(LOOKUP_ROLES)
    public ResponseEntity<ApiResponse<InventoryItemResponse>> getItem(
            @PathVariable Long id,
            @RequestParam(required = false) Long garageId) {

        return ApiResponseUtil.success("Part fetched successfully.", service.getItem(id, garageId));
    }

    @PostMapping("/items/{id}/movements")
    @PreAuthorize(WRITE_ROLES)
    public ResponseEntity<ApiResponse<InventoryItemResponse>> recordMovement(
            @PathVariable Long id,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody StockMovementRequest request) {

        return ApiResponseUtil.created(
                "Stock movement recorded successfully.", service.recordMovement(id, request, idempotencyKey));
    }

    @GetMapping("/movements")
    @PreAuthorize(OVERSIGHT_ROLES)
    public ResponseEntity<ApiResponse<Page<StockMovementResponse>>> listMovements(
            @RequestParam(required = false) Long garageId,
            @RequestParam(required = false) Long itemId,
            @RequestParam(required = false) StockMovementType type,
            @RequestParam(required = false) String jobCardNumber,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {

        return ApiResponseUtil.success(
                "Stock movements fetched successfully.",
                service.listMovements(garageId, itemId, type, jobCardNumber, page, size));
    }

    @GetMapping("/summary")
    @PreAuthorize(OVERSIGHT_ROLES)
    public ResponseEntity<ApiResponse<InventorySummaryResponse>> getSummary(
            @RequestParam(required = false) Long garageId,
            @RequestParam(defaultValue = "false") boolean allGarages) {

        return ApiResponseUtil.success(
                "Inventory summary fetched successfully.", service.getSummary(garageId, allGarages));
    }

    // ------------------------------------------------------------------
    // Photos
    // ------------------------------------------------------------------

    @PostMapping(value = "/items/{id}/photo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize(WRITE_ROLES)
    public ResponseEntity<ApiResponse<InventoryItemResponse>> uploadPhoto(
            @PathVariable Long id,
            @RequestParam("file") MultipartFile file) {

        return ApiResponseUtil.success("Part photo updated successfully.", service.uploadPhoto(id, file));
    }

    /** Authenticated image bytes; never a public link. */
    @GetMapping("/items/{id}/photo")
    @PreAuthorize(InventoryRoles.SCAN)
    public ResponseEntity<byte[]> getPhoto(
            @PathVariable Long id,
            @RequestParam(defaultValue = "thumb") String size,
            @RequestParam(required = false) Long garageId) {

        InventoryService.PhotoContent photo = service.getPhoto(id, size, garageId);

        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(photo.contentType()))
                .cacheControl(CacheControl.maxAge(Duration.ofHours(1)).cachePrivate())
                .body(photo.bytes());
    }

    // ------------------------------------------------------------------
    // Barcodes and labels
    // ------------------------------------------------------------------

    @PostMapping("/items/{id}/barcode")
    @PreAuthorize(WRITE_ROLES)
    public ResponseEntity<ApiResponse<InventoryItemResponse>> issueBarcode(
            @PathVariable Long id,
            @RequestBody(required = false) BarcodeRequest request) {

        boolean reissue = request != null && Boolean.TRUE.equals(request.getReissue());

        return ApiResponseUtil.success("Barcode ready.", service.issueBarcode(id, reissue));
    }

    @DeleteMapping("/items/{id}/barcode")
    @PreAuthorize(WRITE_ROLES)
    public ResponseEntity<ApiResponse<InventoryItemResponse>> disableBarcode(@PathVariable Long id) {

        return ApiResponseUtil.success("Barcode disabled.", service.disableBarcode(id));
    }

    @GetMapping("/items/{id}/barcode.png")
    @PreAuthorize(InventoryRoles.SCAN)
    public ResponseEntity<byte[]> barcodePng(
            @PathVariable Long id,
            @RequestParam(required = false) Long garageId) {

        return ResponseEntity.ok()
                .contentType(MediaType.IMAGE_PNG)
                .cacheControl(CacheControl.noCache().cachePrivate())
                .body(service.barcodePng(id, garageId));
    }

    /** Scanner: resolves a value inside the caller's own garage only (another garage's label = not found). */
    @GetMapping("/barcodes/{value}")
    @PreAuthorize(InventoryRoles.SCAN)
    public ResponseEntity<ApiResponse<InventoryItemResponse>> resolveBarcode(@PathVariable String value) {

        return ApiResponseUtil.success("Part found.", service.resolveBarcode(value));
    }

    @GetMapping("/labels.pdf")
    @PreAuthorize(InventoryRoles.LABELS)
    public ResponseEntity<byte[]> labelsPdf(
            @RequestParam List<Long> itemIds,
            @RequestParam(defaultValue = "1") int copies,
            @RequestParam(required = false) Long garageId) {

        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"inventory-labels.pdf\"")
                .cacheControl(CacheControl.noStore())
                .body(service.labelsPdf(itemIds, copies, garageId));
    }
}
