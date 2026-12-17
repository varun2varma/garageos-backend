package com.garageos.modules.inventory.service.impl;

import com.garageos.core.exception.ResourceNotFoundException;
import com.garageos.core.security.GarageScope;
import com.garageos.modules.inventory.dto.request.SupplierRequest;
import com.garageos.modules.inventory.dto.response.SupplierResponse;
import com.garageos.modules.inventory.entity.InventorySupplier;
import com.garageos.modules.inventory.repository.InventorySupplierRepository;
import com.garageos.modules.inventory.service.InventorySupplierService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;

/** Garage-scoped parts suppliers. Writes: INVENTORY_MANAGER (controller); garage isolation here. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class InventorySupplierServiceImpl implements InventorySupplierService {

    private final InventorySupplierRepository repository;
    private final GarageScope garageScope;

    @Override
    public List<SupplierResponse> list(String search, boolean includeInactive) {

        Long garageId = garageScope.resolveGarageId(garageScope.principal(), null);
        String needle = search == null ? "" : search.trim().toLowerCase(Locale.ROOT);

        return repository.findByGarageIdOrderByNameAscIdAsc(garageId).stream()
                .filter(s -> includeInactive || s.isActive())
                .filter(s -> needle.isEmpty()
                        || s.getName().toLowerCase(Locale.ROOT).contains(needle)
                        || (s.getMobile() != null && s.getMobile().contains(needle))
                        || (s.getContactPerson() != null
                        && s.getContactPerson().toLowerCase(Locale.ROOT).contains(needle)))
                .map(InventorySupplierServiceImpl::toResponse)
                .toList();
    }

    @Override
    public SupplierResponse get(Long id) {
        return toResponse(find(id));
    }

    @Override
    @Transactional
    public SupplierResponse create(SupplierRequest request) {

        Long garageId = garageScope.resolveGarageId(garageScope.principal(), null);

        InventorySupplier supplier = new InventorySupplier();
        supplier.setGarageId(garageId);
        apply(supplier, request);
        supplier.setActive(true);

        return toResponse(repository.save(supplier));
    }

    @Override
    @Transactional
    public SupplierResponse update(Long id, SupplierRequest request) {

        InventorySupplier supplier = find(id);
        apply(supplier, request);

        if (request.getActive() != null) {
            supplier.setActive(request.getActive());
        }

        return toResponse(repository.save(supplier));
    }

    private InventorySupplier find(Long id) {

        Long garageId = garageScope.resolveGarageId(garageScope.principal(), null);

        return repository.findByIdAndGarageId(id, garageId)
                .orElseThrow(() -> new ResourceNotFoundException("Supplier not found."));
    }

    private static void apply(InventorySupplier s, SupplierRequest r) {
        s.setName(r.getName().trim());
        s.setContactPerson(blankToNull(r.getContactPerson()));
        s.setMobile(blankToNull(r.getMobile()));
        s.setEmail(blankToNull(r.getEmail()));
        s.setGstin(r.getGstin() == null || r.getGstin().isBlank() ? null : r.getGstin().trim().toUpperCase(Locale.ROOT));
        s.setAddress(blankToNull(r.getAddress()));
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    static SupplierResponse toResponse(InventorySupplier s) {
        return SupplierResponse.builder()
                .id(s.getId())
                .garageId(s.getGarageId())
                .name(s.getName())
                .contactPerson(s.getContactPerson())
                .mobile(s.getMobile())
                .email(s.getEmail())
                .gstin(s.getGstin())
                .address(s.getAddress())
                .active(s.isActive())
                .createdAt(s.getCreatedAt())
                .updatedAt(s.getUpdatedAt())
                .build();
    }
}
