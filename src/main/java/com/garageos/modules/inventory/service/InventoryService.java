package com.garageos.modules.inventory.service;

import com.garageos.core.enums.inventory.StockMovementType;
import com.garageos.modules.inventory.dto.request.CreateInventoryItemRequest;
import com.garageos.modules.inventory.dto.request.StockMovementRequest;
import com.garageos.modules.inventory.dto.request.UpdateInventoryItemRequest;
import com.garageos.modules.inventory.dto.response.InventoryItemResponse;
import com.garageos.modules.inventory.dto.response.InventorySummaryResponse;
import com.garageos.modules.inventory.dto.response.StockMovementResponse;
import org.springframework.data.domain.Page;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

public interface InventoryService {

    InventoryItemResponse createItem(CreateInventoryItemRequest request);

    InventoryItemResponse updateItem(Long id, UpdateInventoryItemRequest request);

    InventoryItemResponse getItem(Long id, Long garageId);

    /** filter: ALL (default), LOW, OUT. */
    Page<InventoryItemResponse> listItems(
            Long garageId, String search, String filter, boolean includeInactive,
            int page, int size);

    /** filter: ALL (default), LOW, OUT, NO_BARCODE; optional supplier / category filters. */
    Page<InventoryItemResponse> listItems(
            Long garageId, String search, String filter, boolean includeInactive,
            Long supplierId, String category, int page, int size);

    InventorySummaryResponse getSummary(Long garageId);

    InventorySummaryResponse getSummary(Long garageId, boolean allGarages);

    InventoryItemResponse recordMovement(Long itemId, StockMovementRequest request);

    /** Same as {@link #recordMovement(Long, StockMovementRequest)} with an Idempotency-Key header (wins over body). */
    InventoryItemResponse recordMovement(Long itemId, StockMovementRequest request, String idempotencyKeyHeader);

    Page<StockMovementResponse> listMovements(
            Long garageId, Long itemId, StockMovementType type, String jobCardNumber,
            int page, int size);

    // ---- photos ----

    record PhotoContent(byte[] bytes, String contentType) {
    }

    InventoryItemResponse uploadPhoto(Long itemId, MultipartFile file);

    /** size: thumb (default) or full. */
    PhotoContent getPhoto(Long itemId, String size, Long garageId);

    // ---- barcodes / labels ----

    InventoryItemResponse issueBarcode(Long itemId, boolean reissue);

    InventoryItemResponse disableBarcode(Long itemId);

    /** Resolves a scanned value within the caller's garage; unknown / disabled / other garage = not found. */
    InventoryItemResponse resolveBarcode(String value);

    byte[] barcodePng(Long itemId, Long garageId);

    byte[] labelsPdf(List<Long> itemIds, int copies, Long garageId);
}
