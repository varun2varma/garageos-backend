package com.garageos.modules.customer.service.impl;

import com.garageos.core.enums.EstimateStatus;
import com.garageos.core.enums.InvoiceStatus;
import com.garageos.core.enums.JobCardStatus;
import com.garageos.core.enums.PaymentStatus;
import com.garageos.core.enums.QualityCheckStatus;
import com.garageos.modules.customer.dto.response.portal.CustomerProgressNote;
import com.garageos.modules.estimate.entity.Estimate;
import com.garageos.modules.invoice.entity.Invoice;
import com.garageos.modules.qualitycheck.entity.QualityCheckAttempt;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Maps a job card's existing records to the customer-safe progress note shown while the job is being redone
 * (docs/plans/ui-chat-notifications-history-estimate.md, section 4). Pure function: no I/O, no stored state.
 *
 * Priority, first match wins:
 * 1. a supplementary estimate waiting for the customer's decision (it blocks QC pass and invoicing);
 * 2. a replacement invoice that is the current, still unpaid invoice;
 * 3. after a failed quality check: rework in progress, then the final re-check, then "completed".
 *
 * Only fixed customer copy is returned. QC remarks, inspector / technician names and internal cancellation reasons
 * are never read into the note.
 */
public final class CustomerProgressNotes {

    private CustomerProgressNotes() {
    }

    public static final String SUPPLEMENTARY_APPROVAL_REQUIRED = "SUPPLEMENTARY_APPROVAL_REQUIRED";
    public static final String INVOICE_UPDATED = "INVOICE_UPDATED";
    public static final String QUALITY_REWORK_IN_PROGRESS = "QUALITY_REWORK_IN_PROGRESS";
    public static final String FINAL_QUALITY_CHECK = "FINAL_QUALITY_CHECK";
    public static final String QUALITY_CHECK_COMPLETED = "QUALITY_CHECK_COMPLETED";

    /** No note once the job is over. */
    private static final Set<JobCardStatus> FINISHED =
            EnumSet.of(JobCardStatus.DELIVERED, JobCardStatus.CLOSED, JobCardStatus.CANCELLED);

    /** Back in repair (QC failure sends the job to REPAIR_PENDING); ESTIMATE_APPROVED is its legacy synonym. */
    private static final Set<JobCardStatus> IN_REPAIR = EnumSet.of(
            JobCardStatus.REPAIR_PENDING, JobCardStatus.ESTIMATE_APPROVED, JobCardStatus.REPAIR_IN_PROGRESS);

    /** Repair done again, waiting for / undergoing the next quality check. */
    private static final Set<JobCardStatus> AWAITING_RECHECK = EnumSet.of(
            JobCardStatus.REPAIR_COMPLETED, JobCardStatus.WORK_COMPLETED, JobCardStatus.QUALITY_CHECK);

    private static final Set<EstimateStatus> AWAITING_CUSTOMER =
            EnumSet.of(EstimateStatus.SENT_FOR_APPROVAL, EstimateStatus.WAITING_FOR_APPROVAL);

    public static CustomerProgressNote resolve(
            JobCardStatus status,
            LocalDateTime jobCardUpdatedAt,
            List<Estimate> estimates,
            List<Invoice> invoices,
            List<QualityCheckAttempt> attempts) {

        if (status == null || FINISHED.contains(status)) {
            return null;
        }

        // 1. Additional work waiting for the customer.
        for (Estimate estimate : safe(estimates)) {
            if (estimate.isSupplementary() && AWAITING_CUSTOMER.contains(estimate.getStatus())) {
                return CustomerProgressNote.builder()
                        .code(SUPPLEMENTARY_APPROVAL_REQUIRED)
                        .title("Additional work identified")
                        .message("During the repair, our team identified an additional issue that may need "
                                + "attention. We've shared the details and estimated cost for your review. "
                                + "No additional work will begin until you approve it.")
                        .nextStep("Additional approval required")
                        .actionRequired(true)
                        .estimateId(estimate.getId())
                        .updatedAt(estimate.getUpdatedAt())
                        .build();
            }
        }

        // 2. The current invoice replaces a cancelled one and is still to be paid.
        Invoice live = null;
        for (Invoice invoice : safe(invoices)) {
            if (invoice.getInvoiceStatus() != InvoiceStatus.CANCELLED) {
                live = invoice;
            }
        }
        if (live != null && isReplacement(live) && live.getPaymentStatus() != PaymentStatus.PAID) {
            return CustomerProgressNote.builder()
                    .code(INVOICE_UPDATED)
                    .title("Updated invoice available")
                    .message("We've issued an updated invoice to correct the previous document. The earlier "
                            + "invoice is cancelled and has been replaced. Please review the current invoice "
                            + "before making payment.")
                    .invoiceId(live.getId())
                    .updatedAt(live.getGeneratedAt())
                    .build();
        }

        // 3. Quality-check rework, judged by the append-only attempt history.
        List<QualityCheckAttempt> history = safe(attempts).stream()
                .filter(Objects::nonNull)
                .sorted(Comparator.comparing(
                        (QualityCheckAttempt a) -> a.getAttemptNumber() == null ? 0 : a.getAttemptNumber()))
                .toList();
        if (history.isEmpty()) {
            return null;
        }
        QualityCheckAttempt latest = history.get(history.size() - 1);

        if (latest.getResult() == QualityCheckStatus.FAILED) {
            if (IN_REPAIR.contains(status)) {
                return CustomerProgressNote.builder()
                        .code(QUALITY_REWORK_IN_PROGRESS)
                        .title("Additional quality work in progress")
                        .message("Our quality check identified an item that needs further attention. Our team is "
                                + "completing the required work and will carry out another check before your "
                                + "vehicle is ready.")
                        .nextStep("Quality check")
                        .updatedAt(latest.getInspectedAt())
                        .build();
            }
            if (AWAITING_RECHECK.contains(status)) {
                return CustomerProgressNote.builder()
                        .code(FINAL_QUALITY_CHECK)
                        .title("Final quality check")
                        .message("The additional work is complete. Your vehicle is undergoing a final quality check.")
                        .updatedAt(jobCardUpdatedAt != null ? jobCardUpdatedAt : latest.getInspectedAt())
                        .build();
            }
            return null;
        }

        boolean failedBefore = history.stream().anyMatch(a -> a.getResult() == QualityCheckStatus.FAILED);
        if (latest.getResult() == QualityCheckStatus.PASSED && failedBefore
                && status == JobCardStatus.READY_FOR_INVOICE) {
            return CustomerProgressNote.builder()
                    .code(QUALITY_CHECK_COMPLETED)
                    .title("Quality check completed")
                    .message("Your vehicle has passed its quality check and is moving to the next step.")
                    .updatedAt(latest.getInspectedAt())
                    .build();
        }

        return null;
    }

    /** A replacement invoice: it names the cancelled invoice it replaces, or counts beyond version 1 (V99). */
    static boolean isReplacement(Invoice invoice) {
        return invoice.getReplacesInvoiceId() != null
                || (invoice.getVersionNumber() != null && invoice.getVersionNumber() > 1);
    }

    private static <T> List<T> safe(List<T> list) {
        return list == null ? List.of() : list;
    }
}
