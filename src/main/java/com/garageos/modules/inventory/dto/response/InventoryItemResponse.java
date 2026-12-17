package com.garageos.modules.inventory.dto.response;

import lombok.Builder;
import lombok.Getter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Getter
@Builder
public class InventoryItemResponse {

    private Long id;

    private Long garageId;

    private String name;

    private String partNumber;

    private String unit;

    private BigDecimal quantity;

    private BigDecimal reorderLevel;

    private boolean active;

    private boolean lowStock;

    private boolean outOfStock;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    // ---- V90 additions (all additive) ----

    /** Same as {@link #quantity}: on the shelf. */
    private BigDecimal availableQuantity;

    /** Taken for job cards, not yet invoiced. */
    private BigDecimal inProgressQuantity;

    /** Net quantity consumed by invoiced jobs; detail GET only (null in lists). */
    private BigDecimal consumedQuantity;

    private boolean hasBarcode;

    /** Only set when {@link #hasBarcode}. */
    private String barcodeValue;

    private boolean barcodeEnabled;

    /** Relative to /api/v1; only set when {@link #hasBarcode}. */
    private String barcodeImagePath;

    private boolean hasPhoto;

    /** Relative to /api/v1 (authenticated). */
    private String photoPath;

    /** Relative to /api/v1 (authenticated). */
    private String thumbnailPath;

    private Long supplierId;

    private String supplierName;

    private String rackLocation;

    private String category;

    /** Optional link to the central catalog item (V69); lets an estimate line picked from stock carry its catalog identity. */
    private Long catalogItemId;

    private Long averageUnitCostMinor;

    private Long sellingPriceMinor;

    private String currency;
}
