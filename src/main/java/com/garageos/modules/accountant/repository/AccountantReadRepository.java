package com.garageos.modules.accountant.repository;

import com.garageos.core.enums.InvoiceStatus;
import com.garageos.core.enums.PaymentStatus;
import com.garageos.core.enums.payment.PaymentMethod;
import com.garageos.modules.invoice.entity.Invoice;
import com.garageos.modules.payment.entity.Payment;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * Read-only queries behind the Accountant portal. Every method takes the garage ids the caller was already
 * resolved to (through {@code GarageScope}) and filters by them at the query level; nothing here writes.
 * Amounts are the persisted invoice / payment values (never recomputed).
 */
public interface AccountantReadRepository {

    /** Invoice statuses that count as issued (DRAFT and CANCELLED never do). */
    List<InvoiceStatus> ISSUED = List.of(InvoiceStatus.GENERATED, InvoiceStatus.ACCEPTED, InvoiceStatus.PAID);

    record CountAmount(long count, BigDecimal amount) {
    }

    record MethodRow(PaymentMethod method, long count, BigDecimal total) {
    }

    record PaymentLine(LocalDateTime paidAt, PaymentMethod method, BigDecimal amount) {
    }

    /** An issued invoice still awaiting (full) payment, with what has been paid against it so far. */
    record OpenInvoice(Long invoiceId, LocalDateTime generatedAt, BigDecimal grandTotal, BigDecimal paid,
                       PaymentStatus paymentStatus) {
    }

    record ActiveCredit(Long invoiceId, LocalDate dueDate) {
    }

    /** Header totals of invoices that carry the V69 tax snapshot. */
    record SnapshotTotals(long count, BigDecimal taxTotal, BigDecimal cgst, BigDecimal sgst, BigDecimal igst,
                          BigDecimal roundOff, BigDecimal discount, BigDecimal grandTotal, long intraState,
                          long interState) {
    }

    /** Per-GST-rate totals of snapshot invoice lines. */
    record RateRow(BigDecimal ratePercent, long lines, BigDecimal taxable, BigDecimal cgst, BigDecimal sgst,
                   BigDecimal igst, BigDecimal tax) {
    }

    /** Issued invoices from before V69 (no CGST/SGST/IGST split recorded). */
    record LegacyTotals(long count, BigDecimal subtotal, BigDecimal discount, BigDecimal gst, BigDecimal grandTotal) {
    }

    CountAmount issuedInvoices(Collection<Long> garageIds, LocalDateTime from, LocalDateTime to);

    long draftInvoices(Collection<Long> garageIds);

    long cancelledInvoices(Collection<Long> garageIds, LocalDateTime from, LocalDateTime to);

    List<MethodRow> paymentsByMethod(Collection<Long> garageIds, LocalDateTime from, LocalDateTime to);

    List<PaymentLine> paymentLines(Collection<Long> garageIds, LocalDateTime from, LocalDateTime to);

    /** Issued (GENERATED / ACCEPTED) invoices with payment status PENDING or PARTIALLY_PAID. */
    List<OpenInvoice> openInvoices(Collection<Long> garageIds);

    List<ActiveCredit> activeCredits(Collection<Long> garageIds);

    SnapshotTotals snapshotTotals(Collection<Long> garageIds, LocalDateTime from, LocalDateTime to);

    BigDecimal snapshotTaxableValue(Collection<Long> garageIds, LocalDateTime from, LocalDateTime to);

    List<RateRow> snapshotByRate(Collection<Long> garageIds, LocalDateTime from, LocalDateTime to);

    LegacyTotals legacyTotals(Collection<Long> garageIds, LocalDateTime from, LocalDateTime to);

    /** Payments with optional method / invoice payment status / invoice / free-text filters, newest first. */
    Page<Payment> searchPayments(Collection<Long> garageIds, LocalDateTime from, LocalDateTime to,
                                 PaymentMethod method, PaymentStatus invoicePaymentStatus, Long invoiceId,
                                 String query, Pageable pageable);

    /** Invoices with optional status filters, issue-date window and free-text search, newest first. */
    Page<Invoice> searchInvoices(Collection<Long> garageIds, InvoiceStatus invoiceStatus,
                                 PaymentStatus paymentStatus, boolean outstandingOnly, LocalDateTime from,
                                 LocalDateTime to, String query, Pageable pageable);

    /** The given invoices (with job card, customer and vehicle), restricted to the garages. */
    List<Invoice> invoicesByIds(Collection<Long> garageIds, Collection<Long> invoiceIds);

    /** invoiceId -> sum of recorded payments. */
    Map<Long, BigDecimal> paidTotals(Collection<Long> invoiceIds);

    /** userId -> display name. */
    Map<Long, String> userNames(Collection<Long> userIds);
}
