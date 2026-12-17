package com.garageos.core.enums.inventory;

/** Condition of a part returned from a job card before invoicing. */
public enum ReturnCondition {
    /** Goes back to Available. */
    UNUSED,
    /** Recorded as wastage; never goes back to Available. */
    DAMAGED
}
