package com.garageos.core.enums.inventory;

/** Why a stock movement happened (V91). Optional: movements written before V91 have none. */
public enum StockReferenceType {
    /** Posted stock-in receipt line. */
    RECEIPT,
    /** Part taken from the shelf for a job card (Available -> In progress). */
    JOB_USE,
    /** Unused part returned from a job card to the shelf (In progress -> Available). */
    JOB_RETURN,
    /** Shelf stock written off as damaged / expired. */
    WASTAGE,
    /** Stock-take count correction. */
    COUNT,
    /** Manual movement recorded by the inventory manager. */
    MANUAL
}
