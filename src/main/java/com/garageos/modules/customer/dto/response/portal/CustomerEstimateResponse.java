package com.garageos.modules.customer.dto.response.portal;

import com.garageos.core.enums.EstimateStatus;
import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;

@Data
@Builder
public class CustomerEstimateResponse {

    private Long id;

    private String estimateNumber;

    private String jobCardNumber;

    private Long garageId;

    private EstimateStatus status;

    private BigDecimal grandTotal;

    /** ORIGINAL, REVISION or SUPPLEMENTARY (V97): the app labels supplementary estimates as additional work. */
    private com.garageos.core.enums.EstimateType estimateType;

    private Long parentEstimateId;

    private Integer revisionNumber;

    /** Why the additional work / revision was raised. */
    private String revisionReason;

}