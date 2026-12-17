package com.garageos.core.enums;

public enum EstimateStatus {

    DRAFT,

    SENT_FOR_APPROVAL,

    WAITING_FOR_APPROVAL,

    APPROVED,

    REJECTED,

    EXPIRED,

    /** Replaced by a newer REVISION before the customer approved it; kept as history, never approvable. */
    SUPERSEDED

}