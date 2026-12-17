package com.garageos.modules.estimate.entity;

import com.garageos.core.audit.BaseEntity;
import com.garageos.core.enums.EstimateStatus;
import com.garageos.core.enums.EstimateType;
import com.garageos.modules.jobcard.entity.JobCard;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.FieldDefaults;

import java.math.BigDecimal;

@Getter
@Setter
@NoArgsConstructor
@Entity
@org.hibernate.annotations.BatchSize(size = 50)
@Table(name = "estimate")
@FieldDefaults(level = AccessLevel.PRIVATE)
public class Estimate extends BaseEntity {

    @Column(nullable = false, unique = true)
    String estimateNumber;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "job_card_id", nullable = false)
    JobCard jobCard;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    EstimateStatus status;

    @Column(nullable = false, precision = 12, scale = 2)
    BigDecimal subtotal;

    @Column(nullable = false, precision = 12, scale = 2)
    BigDecimal discount;

    @Column(nullable = false, precision = 12, scale = 2)
    BigDecimal gst;

    @Column(nullable = false, precision = 12, scale = 2)
    BigDecimal grandTotal;

    @Column(columnDefinition = "TEXT")
    String remarks;

    /** Who prepared this estimate (V82). The preparer only - never the approver. Null for historical rows. */
    @Column(name = "generated_by_user_id")
    Long generatedByUserId;

    /** ORIGINAL (all pre-V97 rows), REVISION or SUPPLEMENTARY (V97). */
    @Enumerated(EnumType.STRING)
    @Column(name = "estimate_type", nullable = false, length = 20)
    EstimateType estimateType = EstimateType.ORIGINAL;

    /** The estimate this revision replaces / this supplementary estimate adds to (V97). Null for an ORIGINAL. */
    @Column(name = "parent_estimate_id")
    Long parentEstimateId;

    /** 0 for the ORIGINAL; revisions and supplementary estimates count up from 1 (V97). */
    @Column(name = "revision_number", nullable = false)
    Integer revisionNumber = 0;

    /** Staff reason for a revision or for the additional work, shown to the customer (V97). */
    @Column(name = "revision_reason", columnDefinition = "TEXT")
    String revisionReason;

    /** Null-safe: a legacy / hand-built row without a type is an ORIGINAL. */
    public boolean isSupplementary() {
        return estimateType == EstimateType.SUPPLEMENTARY;
    }
}