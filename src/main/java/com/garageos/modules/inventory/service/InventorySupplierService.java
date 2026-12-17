package com.garageos.modules.inventory.service;

import com.garageos.modules.inventory.dto.request.SupplierRequest;
import com.garageos.modules.inventory.dto.response.SupplierResponse;

import java.util.List;

public interface InventorySupplierService {

    List<SupplierResponse> list(String search, boolean includeInactive);

    SupplierResponse get(Long id);

    SupplierResponse create(SupplierRequest request);

    SupplierResponse update(Long id, SupplierRequest request);
}
