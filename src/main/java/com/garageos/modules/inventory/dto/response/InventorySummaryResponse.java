package com.garageos.modules.inventory.dto.response;

import lombok.Builder;
import lombok.Getter;

import java.math.BigDecimal;
import java.util.List;

/** Real counts for one garage's active inventory items. */
@Getter
@Builder
public class InventorySummaryResponse {

    private long totalActiveItems;

    private long lowStockCount;

    private long outOfStockCount;

    // ---- V90 additions ----

    /** Shelf value of active items that have a cost (quantity x average unit cost), in paise. */
    private Long stockValueMinor;

    /** Active items with no cost yet (not included in {@link #stockValueMinor}). */
    private long itemsWithoutCost;

    private BigDecimal inProgressQty;

    /** In-progress job usage valued at the unit cost snapshotted when used (usage without a cost excluded). */
    private Long inProgressValueMinor;

    private long itemsWithoutBarcode;

    /** The garages these figures cover. */
    private List<Long> garageIds;
}
