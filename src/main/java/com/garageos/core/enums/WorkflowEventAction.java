package com.garageos.core.enums;

/**
 * Named, audited job-card workflow actions recorded in job_card_workflow_event (V97). Rows are immutable history:
 * a later action never rewrites or erases an earlier one.
 */
public enum WorkflowEventAction {

    /** A manager asked for the inspection to be redone / extended. */
    REINSPECTION_REQUESTED,

    /** A manager sent the job back from quality check / ready-for-invoice to repair. */
    RETURNED_TO_REPAIR,

    /** A manager replaced a not-yet-approved estimate with a new revision. */
    ESTIMATE_REVISION_REQUESTED,

    /** A new complaint / finding was recorded after the inspection was completed. */
    ADDITIONAL_FINDING_RECORDED,

    SUPPLEMENTARY_ESTIMATE_CREATED,
    SUPPLEMENTARY_ESTIMATE_SENT,
    SUPPLEMENTARY_ESTIMATE_APPROVED,
    SUPPLEMENTARY_ESTIMATE_DECLINED,

    QC_PASSED,
    QC_FAILED,

    /** Repair tasks were reopened for rework (after a failed QC or a return-to-repair). */
    REWORK_ASSIGNED,

    INVOICE_CANCELLED,
    REPLACEMENT_INVOICE_GENERATED
}
