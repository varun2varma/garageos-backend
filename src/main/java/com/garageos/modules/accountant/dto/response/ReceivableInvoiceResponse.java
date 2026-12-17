package com.garageos.modules.accountant.dto.response;

import lombok.Builder;
import lombok.Getter;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** One unpaid / part-paid issued invoice with its age and outstanding balance (integer paise). */
@Getter
@Builder
public class ReceivableInvoiceResponse {

    private Long invoiceId;

    private String invoiceNumber;

    private String jobCardNumber;

    private String customerName;

    private String vehicleRegistration;

    private String invoiceStatus;

    private String paymentStatus;

    private LocalDateTime generatedAt;

    private long ageDays;

    private String bucket;

    /** Invoice header amounts as stored (gst keeps the invoice's legacy meaning, as on /payments/invoices). */
    private Long subtotalMinor;

    private Long discountMinor;

    private Long gstMinor;

    private long grandTotalMinor;

    private long paidMinor;

    private long outstandingMinor;

    /** Due date of an active Owner credit authorization, or null when there is none. */
    private LocalDate creditDueDate;

    private boolean creditOverdue;

    /** Days past the credit due date when the credit is overdue, otherwise null. */
    private Long daysPastCreditDue;
}
