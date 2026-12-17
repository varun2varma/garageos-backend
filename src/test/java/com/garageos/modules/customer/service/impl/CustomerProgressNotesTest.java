package com.garageos.modules.customer.service.impl;

import static org.assertj.core.api.Assertions.assertThat;

import com.garageos.core.enums.EstimateStatus;
import com.garageos.core.enums.EstimateType;
import com.garageos.core.enums.InvoiceStatus;
import com.garageos.core.enums.JobCardStatus;
import com.garageos.core.enums.PaymentStatus;
import com.garageos.core.enums.QualityCheckStatus;
import com.garageos.modules.customer.dto.response.portal.CustomerProgressNote;
import com.garageos.modules.estimate.entity.Estimate;
import com.garageos.modules.invoice.entity.Invoice;
import com.garageos.modules.qualitycheck.entity.QualityCheckAttempt;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;

/** One test per customer progress-note mapping (spec section 4), plus priority and "no internal detail". */
class CustomerProgressNotesTest {

    private static final LocalDateTime T = LocalDateTime.of(2026, 12, 17, 8, 40);

    private static Estimate estimate(long id, EstimateType type, EstimateStatus status) {
        Estimate e = new Estimate();
        e.setId(id);
        e.setEstimateType(type);
        e.setStatus(status);
        e.setUpdatedAt(T);
        return e;
    }

    private static Invoice invoice(long id, int version, Long replaces, InvoiceStatus status, PaymentStatus payment) {
        Invoice i = new Invoice();
        i.setId(id);
        i.setVersionNumber(version);
        i.setReplacesInvoiceId(replaces);
        i.setInvoiceStatus(status);
        i.setPaymentStatus(payment);
        i.setGeneratedAt(T);
        i.setCancelReason("Wrong GST rate typed by advisor");
        return i;
    }

    private static QualityCheckAttempt attempt(int number, QualityCheckStatus result) {
        QualityCheckAttempt a = new QualityCheckAttempt();
        a.setAttemptNumber(number);
        a.setResult(result);
        a.setInspectedAt(T.plusMinutes(number));
        a.setInspectedBy("Ravi Inspector");
        a.setRemarks("Brake pad fitted loosely by technician Suresh");
        return a;
    }

    private static final Estimate ORIGINAL = estimate(1, EstimateType.ORIGINAL, EstimateStatus.APPROVED);

    @Test
    void failedQcAndBackInRepair_isAdditionalQualityWorkInProgress() {
        for (JobCardStatus status : List.of(JobCardStatus.REPAIR_PENDING, JobCardStatus.REPAIR_IN_PROGRESS)) {
            CustomerProgressNote note = CustomerProgressNotes.resolve(status, T, List.of(ORIGINAL), List.of(),
                    List.of(attempt(1, QualityCheckStatus.FAILED)));

            assertThat(note.getCode()).isEqualTo(CustomerProgressNotes.QUALITY_REWORK_IN_PROGRESS);
            assertThat(note.getTitle()).isEqualTo("Additional quality work in progress");
            assertThat(note.getMessage()).startsWith("Our quality check identified an item that needs further attention.");
            assertThat(note.getNextStep()).isEqualTo("Quality check");
            assertThat(note.isActionRequired()).isFalse();
            assertThat(note.getUpdatedAt()).isEqualTo(T.plusMinutes(1));
        }
    }

    @Test
    void reworkDoneAndBackAtQc_isFinalQualityCheck() {
        for (JobCardStatus status : List.of(JobCardStatus.REPAIR_COMPLETED, JobCardStatus.QUALITY_CHECK)) {
            CustomerProgressNote note = CustomerProgressNotes.resolve(status, T.plusHours(1), List.of(ORIGINAL),
                    List.of(), List.of(attempt(1, QualityCheckStatus.FAILED)));

            assertThat(note.getCode()).isEqualTo(CustomerProgressNotes.FINAL_QUALITY_CHECK);
            assertThat(note.getTitle()).isEqualTo("Final quality check");
            assertThat(note.getMessage())
                    .isEqualTo("The additional work is complete. Your vehicle is undergoing a final quality check.");
            assertThat(note.getUpdatedAt()).isEqualTo(T.plusHours(1));
        }
    }

    @Test
    void passedAfterAFailure_isQualityCheckCompleted_butAFirstTimePassSaysNothing() {
        CustomerProgressNote note = CustomerProgressNotes.resolve(JobCardStatus.READY_FOR_INVOICE, T, List.of(ORIGINAL),
                List.of(), List.of(attempt(2, QualityCheckStatus.PASSED), attempt(1, QualityCheckStatus.FAILED)));

        assertThat(note.getCode()).isEqualTo(CustomerProgressNotes.QUALITY_CHECK_COMPLETED);
        assertThat(note.getTitle()).isEqualTo("Quality check completed");

        assertThat(CustomerProgressNotes.resolve(JobCardStatus.READY_FOR_INVOICE, T, List.of(ORIGINAL), List.of(),
                List.of(attempt(1, QualityCheckStatus.PASSED)))).isNull();
    }

    @Test
    void openSupplementaryWaitingForCustomer_isAdditionalApprovalRequired_andWinsOverRework() {
        Estimate extra = estimate(2, EstimateType.SUPPLEMENTARY, EstimateStatus.WAITING_FOR_APPROVAL);

        CustomerProgressNote note = CustomerProgressNotes.resolve(JobCardStatus.REPAIR_IN_PROGRESS, T,
                List.of(ORIGINAL, extra), List.of(), List.of(attempt(1, QualityCheckStatus.FAILED)));

        assertThat(note.getCode()).isEqualTo(CustomerProgressNotes.SUPPLEMENTARY_APPROVAL_REQUIRED);
        assertThat(note.getTitle()).isEqualTo("Additional work identified");
        assertThat(note.getMessage()).endsWith("No additional work will begin until you approve it.");
        assertThat(note.getNextStep()).isEqualTo("Additional approval required");
        assertThat(note.isActionRequired()).isTrue();
        assertThat(note.getEstimateId()).isEqualTo(2L);
    }

    @Test
    void draftOrDecidedSupplementary_needsNoDecision() {
        for (EstimateStatus status : List.of(EstimateStatus.DRAFT, EstimateStatus.APPROVED, EstimateStatus.REJECTED)) {
            assertThat(CustomerProgressNotes.resolve(JobCardStatus.REPAIR_IN_PROGRESS, T,
                    List.of(ORIGINAL, estimate(2, EstimateType.SUPPLEMENTARY, status)), List.of(), List.of()))
                    .isNull();
        }
    }

    @Test
    void unpaidReplacementInvoice_isUpdatedInvoiceAvailable() {
        Invoice cancelled = invoice(10, 1, null, InvoiceStatus.CANCELLED, PaymentStatus.PENDING);
        Invoice current = invoice(11, 2, 10L, InvoiceStatus.GENERATED, PaymentStatus.PENDING);

        CustomerProgressNote note = CustomerProgressNotes.resolve(JobCardStatus.INVOICE_GENERATED, T,
                List.of(ORIGINAL), List.of(cancelled, current), List.of(attempt(1, QualityCheckStatus.PASSED)));

        assertThat(note.getCode()).isEqualTo(CustomerProgressNotes.INVOICE_UPDATED);
        assertThat(note.getTitle()).isEqualTo("Updated invoice available");
        assertThat(note.getMessage()).endsWith("Please review the current invoice before making payment.");
        assertThat(note.getInvoiceId()).isEqualTo(11L);
    }

    @Test
    void firstInvoice_paidReplacement_andFinishedJobs_sayNothing() {
        assertThat(CustomerProgressNotes.resolve(JobCardStatus.INVOICE_GENERATED, T, List.of(ORIGINAL),
                List.of(invoice(10, 1, null, InvoiceStatus.GENERATED, PaymentStatus.PENDING)), List.of())).isNull();

        assertThat(CustomerProgressNotes.resolve(JobCardStatus.PAYMENT_COMPLETED, T, List.of(ORIGINAL),
                List.of(invoice(10, 1, null, InvoiceStatus.CANCELLED, PaymentStatus.PENDING),
                        invoice(11, 2, 10L, InvoiceStatus.PAID, PaymentStatus.PAID)), List.of())).isNull();

        for (JobCardStatus finished : List.of(JobCardStatus.DELIVERED, JobCardStatus.CLOSED, JobCardStatus.CANCELLED)) {
            assertThat(CustomerProgressNotes.resolve(finished, T,
                    List.of(ORIGINAL, estimate(2, EstimateType.SUPPLEMENTARY, EstimateStatus.WAITING_FOR_APPROVAL)),
                    List.of(), List.of(attempt(1, QualityCheckStatus.FAILED)))).isNull();
        }

        assertThat(CustomerProgressNotes.resolve(JobCardStatus.REPAIR_IN_PROGRESS, T, List.of(ORIGINAL), List.of(),
                List.of())).isNull();
        assertThat(CustomerProgressNotes.resolve(null, T, null, null, null)).isNull();
    }

    @Test
    void notesNeverCarryRemarksNamesOrInternalReasons() {
        List<CustomerProgressNote> notes = List.of(
                CustomerProgressNotes.resolve(JobCardStatus.REPAIR_PENDING, T, List.of(ORIGINAL), List.of(),
                        List.of(attempt(1, QualityCheckStatus.FAILED))),
                CustomerProgressNotes.resolve(JobCardStatus.QUALITY_CHECK, T, List.of(ORIGINAL), List.of(),
                        List.of(attempt(1, QualityCheckStatus.FAILED))),
                CustomerProgressNotes.resolve(JobCardStatus.INVOICE_GENERATED, T, List.of(ORIGINAL),
                        List.of(invoice(10, 1, null, InvoiceStatus.CANCELLED, PaymentStatus.PENDING),
                                invoice(11, 2, 10L, InvoiceStatus.GENERATED, PaymentStatus.PENDING)), List.of()));

        for (CustomerProgressNote note : notes) {
            String text = note.getTitle() + " " + note.getMessage() + " " + note.getNextStep();
            assertThat(text).doesNotContain("Ravi", "Suresh", "loosely", "GST rate", "advisor")
                    .doesNotContainIgnoringCase("failed");
        }
    }
}
