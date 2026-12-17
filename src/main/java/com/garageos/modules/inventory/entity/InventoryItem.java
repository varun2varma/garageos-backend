package com.garageos.modules.inventory.entity;

import com.garageos.core.audit.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.FieldDefaults;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** A stocked part of one garage (V68). Quantity is only ever changed through a StockMovement. */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "inventory_item")
@FieldDefaults(level = AccessLevel.PRIVATE)
public class InventoryItem extends BaseEntity {

    @Column(name = "garage_id", nullable = false)
    Long garageId;

    @Column(nullable = false, length = 150)
    String name;

    @Column(name = "part_number", length = 60)
    String partNumber;

    @Column(nullable = false, length = 20)
    String unit;

    @Column(nullable = false, precision = 12, scale = 3)
    BigDecimal quantity = BigDecimal.ZERO;

    @Column(name = "reorder_level", nullable = false, precision = 12, scale = 3)
    BigDecimal reorderLevel = BigDecimal.ZERO;

    @Column(nullable = false)
    boolean active = true;

    /** Optional link to the central catalog; stock and prices stay garage-specific (V69). */
    @Column(name = "catalog_item_id")
    Long catalogItemId;

    /** GarageST-generated Code 128 value (V90): opaque, unique per garage, never a DB id / price / qty. */
    @Column(name = "barcode_value", length = 32)
    String barcodeValue;

    /** A disabled barcode no longer resolves; its value is never reused. */
    @Column(name = "barcode_enabled", nullable = false)
    boolean barcodeEnabled = true;

    @Column(name = "photo_object_key", length = 512)
    String photoObjectKey;

    @Column(name = "thumbnail_object_key", length = 512)
    String thumbnailObjectKey;

    @Column(name = "photo_updated_at")
    LocalDateTime photoUpdatedAt;

    @Column(name = "supplier_id")
    Long supplierId;

    @Column(name = "rack_location", length = 60)
    String rackLocation;

    @Column(length = 60)
    String category;

    /** Weighted-average unit cost of shelf stock, in paise; null until a cost is known. */
    @Column(name = "average_unit_cost_minor")
    Long averageUnitCostMinor;

    @Column(name = "selling_price_minor")
    Long sellingPriceMinor;

    /** "In progress": taken for a job card and not yet invoiced (V90). {@link #quantity} stays "Available". */
    @Column(name = "in_progress_quantity", nullable = false, precision = 12, scale = 3)
    BigDecimal inProgressQuantity = BigDecimal.ZERO;

    /** True when the item has a barcode that currently resolves. */
    public boolean hasBarcode() {
        return barcodeValue != null && barcodeEnabled;
    }

    public boolean isOutOfStock() {
        return quantity.signum() <= 0;
    }

    /** In stock, but at or below the reorder level. */
    public boolean isLowStock() {
        return quantity.signum() > 0 && quantity.compareTo(reorderLevel) <= 0;
    }
}
