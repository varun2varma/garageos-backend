package com.garageos.modules.inventory.service;

import com.garageos.core.enums.inventory.ReceiptStatus;
import com.garageos.modules.inventory.dto.request.CreateReceiptRequest;
import com.garageos.modules.inventory.dto.response.ReceiptResponse;
import org.springframework.data.domain.Page;

public interface InventoryReceiptService {

    ReceiptResponse create(CreateReceiptRequest request, String idempotencyKeyHeader);

    /** Posts a draft exactly once; posting an already-posted receipt returns it unchanged. */
    ReceiptResponse post(Long id);

    ReceiptResponse get(Long id);

    Page<ReceiptResponse> list(ReceiptStatus status, int page, int size);
}
