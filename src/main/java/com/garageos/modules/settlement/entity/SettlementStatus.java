package com.garageos.modules.settlement.entity;

/** Lifecycle of a test-mode platform settlement. The invoice's own payment status is never changed by this module. */
public enum SettlementStatus {

    /** Payment recorded; the garage's net amount has not been (simulated as) transferred yet. */
    SETTLEMENT_READY,

    /** A simulated payout to the garage's registered bank account has been recorded. No real money moved. */
    SIMULATED_TRANSFERRED
}
