package com.garageos.modules.inventory.dto.response;

import lombok.Builder;
import lombok.Getter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Getter
@Builder
public class ConsumptionReportResponse {

    private LocalDate from;
    private LocalDate to;
    private List<Long> garageIds;
    /** Consumed value at the unit cost snapshotted when each part was used (usage without a cost excluded). */
    private long totalValueMinor;
    private long wastedValueMinor;
    /** Consumed usage rows without a cost snapshot (not valued). */
    private long linesWithoutCost;
    private List<ByItem> byItem;
    private List<ByJob> byJob;

    @Getter
    @Builder
    public static class ByItem {
        private Long itemId;
        private String itemName;
        private String partNumber;
        private String unit;
        private BigDecimal quantity;
        private long valueMinor;
        private BigDecimal wastedQuantity;
        private long wastedValueMinor;
    }

    @Getter
    @Builder
    public static class ByJob {
        private Long jobCardId;
        private String jobCardNumber;
        /** Sum of quantities across parts (mixed units). */
        private BigDecimal quantity;
        private int lineCount;
        private long valueMinor;
    }
}
