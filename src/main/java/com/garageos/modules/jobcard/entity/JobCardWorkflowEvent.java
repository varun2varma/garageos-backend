package com.garageos.modules.jobcard.entity;

import com.garageos.core.audit.BaseEntity;
import com.garageos.core.enums.JobCardStatus;
import com.garageos.core.enums.WorkflowEventAction;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.FieldDefaults;

/**
 * One immutable step of a job card's revision history (V97): a named "go back" or revision action with who did it,
 * why, and the status it moved from / to. Rows are only ever inserted (the table has an append-only trigger), so a
 * later action never erases an earlier one.
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@org.hibernate.annotations.Immutable
@Table(name = "job_card_workflow_event")
@FieldDefaults(level = AccessLevel.PRIVATE)
public class JobCardWorkflowEvent extends BaseEntity {

    @Column(name = "job_card_id", nullable = false, updatable = false)
    Long jobCardId;

    @Column(name = "garage_id", updatable = false)
    Long garageId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 50, updatable = false)
    WorkflowEventAction action;

    @Enumerated(EnumType.STRING)
    @Column(name = "from_status", length = 30, updatable = false)
    JobCardStatus fromStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "to_status", length = 30, updatable = false)
    JobCardStatus toStatus;

    @Column(columnDefinition = "TEXT", updatable = false)
    String reason;

    @Column(name = "actor_user_id", updatable = false)
    Long actorUserId;

    @Column(name = "actor_role", length = 50, updatable = false)
    String actorRole;

    /** What the action produced or acted on (ESTIMATE, INVOICE, QUALITY_CHECK_ATTEMPT, COMPLAINT), with its id. */
    @Column(name = "reference_type", length = 30, updatable = false)
    String referenceType;

    @Column(name = "reference_id", updatable = false)
    Long referenceId;
}
