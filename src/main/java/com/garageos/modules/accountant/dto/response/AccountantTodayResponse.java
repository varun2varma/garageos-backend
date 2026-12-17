package com.garageos.modules.accountant.dto.response;

import lombok.Builder;
import lombok.Getter;

import java.time.LocalDate;
import java.util.List;

/**
 * The Accountant's day at a glance. Billed (invoices issued) and collected (payments recorded) are separate
 * figures and never added together. "Overdue" exists only for Owner-authorized credit, the one place a due date is
 * recorded; plain unpaid invoices are reported by age, not as overdue. Amounts are integer paise (INR).
 */
@Getter
@Builder
public class AccountantTodayResponse {

    private LocalDate date;

    private String currency;

    /** Invoices issued today (GENERATED / ACCEPTED / PAID) and their billed grand total. */
    private long invoicesIssuedCount;

    private long invoicesBilledMinor;

    /** Payments recorded today. */
    private long paymentsCount;

    private long collectedMinor;

    private List<AccountantMethodTotal> byMethod;

    /** All issued invoices still awaiting (full) payment, any issue date. */
    private long pendingCollectionsCount;

    private long pendingCollectionsMinor;

    private long partiallyPaidCount;

    /** Of the invoices issued today, those not yet fully paid. */
    private long unpaidIssuedTodayCount;

    private long unpaidIssuedTodayMinor;

    /** Active Owner credit authorizations; overdue = due date before today and the invoice still unpaid. */
    private long creditActiveCount;

    private long creditOverdueCount;

    private long creditOverdueMinor;

    private long creditDueTodayCount;

    /** Invoices saved as DRAFT and not issued yet. */
    private long draftInvoiceCount;

    /** Age in days of the oldest unpaid invoice, or null when nothing is outstanding. */
    private Long oldestOpenInvoiceDays;
}
