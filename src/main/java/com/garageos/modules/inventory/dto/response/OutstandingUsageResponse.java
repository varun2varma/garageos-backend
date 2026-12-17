package com.garageos.modules.inventory.dto.response;

import lombok.Builder;
import lombok.Getter;

import java.math.BigDecimal;
import java.util.List;

/** Parts still In progress on a job card (to warn before closing / cancelling it; nothing is changed). */
@Getter
@Builder
public class OutstandingUsageResponse {

    private Long jobCardId;
    private String jobCardNumber;
    /** Number of usage rows still IN_PROGRESS. */
    private int count;
    /** Sum of their remaining quantities (mixed units; for display as "N parts"). */
    private BigDecimal totalQuantity;
    private List<JobUsageResponse> usages;
}
