package com.garageos.modules.qualitycheck.entity;

import com.garageos.core.audit.BaseEntity;
import com.garageos.core.enums.QualityCheckStatus;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * One decided quality-check attempt (V98). Append-only: a failed attempt keeps its inspector, remarks and time even
 * after QC is restarted and passed later.
 */
@Entity
@org.hibernate.annotations.Immutable
@Table(name = "quality_check_attempt")
@Getter
@Setter
@NoArgsConstructor
public class QualityCheckAttempt extends BaseEntity {

    @Column(name = "job_card_id", nullable = false, updatable = false)
    private Long jobCardId;

    @Column(name = "quality_check_id", updatable = false)
    private Long qualityCheckId;

    @Column(name = "attempt_number", nullable = false, updatable = false)
    private Integer attemptNumber;

    /** PASSED or FAILED. */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, updatable = false)
    private QualityCheckStatus result;

    @Column(name = "inspected_by", length = 100, updatable = false)
    private String inspectedBy;

    @Column(name = "inspected_by_user_id", updatable = false)
    private Long inspectedByUserId;

    @Column(columnDefinition = "TEXT", updatable = false)
    private String remarks;

    @Column(name = "inspected_at", nullable = false, updatable = false)
    private LocalDateTime inspectedAt;
}
