package com.garageos.modules.estimate.dto.response;

import lombok.Builder;
import lombok.Getter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Getter
@Builder
public class EstimateResponse {

    private Long id;

    private String estimateNumber;

    private Long jobCardId;

    /** Human-readable business number of the job card (e.g. G001-JC-2026-000001); jobCardId stays the API key. */
    private String jobCardNumber;

    private String status;

    private BigDecimal subtotal;

    private BigDecimal discount;

    private BigDecimal gst;

    private BigDecimal grandTotal;

    private String remarks;

    /** ORIGINAL, REVISION or SUPPLEMENTARY. */
    private String estimateType;

    /** The estimate a revision replaces / a supplementary estimate adds to; null for an ORIGINAL. */
    private Long parentEstimateId;

    private Integer revisionNumber;

    /** Why the revision / additional work was raised (shown to the customer). */
    private String revisionReason;

    /**
     * When this estimate (version) was created: the persisted created_at, a server-clock (UTC) instant without an
     * offset. Read-only history data for the job timeline; never an approval time.
     */
    private LocalDateTime createdAt;

}