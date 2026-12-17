package com.garageos.core.enums.inventory;

/** Lifecycle of a part recorded as used on a job card (V93). */
public enum JobUsageStatus {
    /** Taken from the shelf for the job, not yet invoiced (counts in the item's In progress quantity). */
    IN_PROGRESS,
    /** The job's invoice was generated: the net remaining quantity is consumed. */
    CONSUMED,
    /** Fully returned to the shelf unused before invoicing. */
    RETURNED,
    /** Fully accounted for before invoicing, with at least some quantity recorded as damaged / wasted. */
    WASTED
}
