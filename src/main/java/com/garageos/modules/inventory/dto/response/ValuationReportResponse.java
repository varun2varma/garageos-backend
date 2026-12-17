package com.garageos.modules.inventory.dto.response;

import lombok.Builder;
import lombok.Getter;

import java.math.BigDecimal;
import java.util.List;

@Getter
@Builder
public class ValuationReportResponse {

    private List<Long> garageIds;
    private long totalStockValueMinor;
    private long totalInProgressValueMinor;
    private long itemsWithoutCost;
    private List<Row> items;

    @Getter
    @Builder
    public static class Row {
        private Long itemId;
        private Long garageId;
        private String itemName;
        private String partNumber;
        private String unit;
        private BigDecimal availableQuantity;
        private BigDecimal inProgressQuantity;
        /** null = no cost yet; then the value fields are null too (never shown as 0). */
        private Long averageUnitCostMinor;
        private Long stockValueMinor;
        private Long inProgressValueMinor;
    }
}
