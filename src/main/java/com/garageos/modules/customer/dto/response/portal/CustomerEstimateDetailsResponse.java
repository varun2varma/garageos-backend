package com.garageos.modules.customer.dto.response.portal;

import com.garageos.modules.estimate.dto.response.EstimateResponse;
import com.garageos.modules.estimateitem.dto.response.EstimateItemResponse;
import lombok.Builder;
import lombok.Data;

import java.util.List;

@Data
@Builder
public class CustomerEstimateDetailsResponse {

    private EstimateResponse estimate;

    private Long garageId;

    private List<EstimateItemResponse> items;

    /**
     * Supplementary estimates only (V97): the work the customer ALREADY approved on the original estimate, shown
     * next to the new work so the two are never confused. Empty for any other estimate.
     */
    private List<EstimateItemResponse> previouslyApprovedItems;

    /** Supplementary estimates only: the approved original estimate's number. */
    private String previouslyApprovedEstimateNumber;

    /**
     * Supplementary estimates only: the total of the work already approved on this job before this estimate - the
     * original estimate plus any other approved additional estimate. Lets the customer see original vs additional
     * and the updated total if approved. Null for any other estimate.
     */
    private java.math.BigDecimal previouslyApprovedGrandTotal;

}