package com.garageos.modules.inventory.service.impl;

import com.garageos.modules.inventory.dto.response.InventoryItemResponse;
import com.garageos.modules.inventory.entity.InventoryItem;
import com.garageos.modules.inventory.entity.InventorySupplier;
import com.garageos.modules.inventory.repository.InventorySupplierRepository;

import java.math.BigDecimal;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/** Builds item responses (shared by the item, usage and scanner flows). */
public final class InventoryItemViews {

    private InventoryItemViews() {
    }

    public static String thumbnailPath(InventoryItem i) {
        return i.getThumbnailObjectKey() == null ? null
                : "/inventory/items/" + i.getId() + "/photo?size=thumb&v=" + version(i);
    }

    public static String photoPath(InventoryItem i) {
        return i.getPhotoObjectKey() == null ? null
                : "/inventory/items/" + i.getId() + "/photo?size=full&v=" + version(i);
    }

    private static long version(InventoryItem i) {
        return i.getPhotoUpdatedAt() == null ? 0 : i.getPhotoUpdatedAt().toEpochSecond(ZoneOffset.UTC);
    }

    public static Map<Long, String> supplierNames(
            InventorySupplierRepository repository, Collection<InventoryItem> items) {

        Set<Long> ids = items.stream()
                .map(InventoryItem::getSupplierId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());

        if (ids.isEmpty() || repository == null) {
            return Map.of();
        }

        return repository.findByIdIn(ids).stream()
                .collect(Collectors.toMap(InventorySupplier::getId, InventorySupplier::getName));
    }

    public static InventoryItemResponse toResponse(InventoryItem i, String supplierName, BigDecimal consumed) {

        boolean hasBarcode = i.hasBarcode();

        return InventoryItemResponse.builder()
                .id(i.getId())
                .garageId(i.getGarageId())
                .name(i.getName())
                .partNumber(i.getPartNumber())
                .unit(i.getUnit())
                .quantity(i.getQuantity())
                .reorderLevel(i.getReorderLevel())
                .active(i.isActive())
                .lowStock(i.isActive() && i.isLowStock())
                .outOfStock(i.isActive() && i.isOutOfStock())
                .createdAt(i.getCreatedAt())
                .updatedAt(i.getUpdatedAt())
                .availableQuantity(i.getQuantity())
                .inProgressQuantity(i.getInProgressQuantity() == null ? BigDecimal.ZERO : i.getInProgressQuantity())
                .consumedQuantity(consumed)
                .hasBarcode(hasBarcode)
                .barcodeValue(hasBarcode ? i.getBarcodeValue() : null)
                .barcodeEnabled(i.isBarcodeEnabled())
                .barcodeImagePath(hasBarcode ? "/inventory/items/" + i.getId() + "/barcode.png" : null)
                .hasPhoto(i.getPhotoObjectKey() != null)
                .photoPath(photoPath(i))
                .thumbnailPath(thumbnailPath(i))
                .supplierId(i.getSupplierId())
                .supplierName(supplierName)
                .rackLocation(i.getRackLocation())
                .category(i.getCategory())
                .catalogItemId(i.getCatalogItemId())
                .averageUnitCostMinor(i.getAverageUnitCostMinor())
                .sellingPriceMinor(i.getSellingPriceMinor())
                .currency("INR")
                .build();
    }
}
