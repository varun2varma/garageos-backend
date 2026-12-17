package com.garageos.modules.inventory.dto.response;

import lombok.Builder;
import lombok.Getter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Getter
@Builder
public class JobUsageResponse {

    private Long id;
    private Long garageId;
    private Long itemId;
    private String itemName;
    private String partNumber;
    private String unit;
    private String thumbnailPath;
    private Long jobCardId;
    private String jobCardNumber;
    /** Taken from the shelf. */
    private BigDecimal quantity;
    private BigDecimal returnedQuantity;
    private BigDecimal wastedQuantity;
    /** quantity - returned - wasted. */
    private BigDecimal remainingQuantity;
    /** remainingQuantity when CONSUMED, else 0. */
    private BigDecimal consumedQuantity;
    /** IN_PROGRESS, CONSUMED, RETURNED, WASTED. */
    private String status;
    private Long unitCostSnapshotMinor;
    private Long usedByUserId;
    private String usedByName;
    private LocalDateTime usedAt;
    private LocalDateTime consumedAt;
    private Long invoiceId;
    private String notes;
    /** The item's balances after this request (for an immediate UI refresh). */
    private BigDecimal itemAvailableQuantity;
    private BigDecimal itemInProgressQuantity;
}
