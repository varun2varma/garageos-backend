package com.garageos.modules.invoice.service;

import com.garageos.core.enums.*;
import com.garageos.core.exception.BusinessException;
import com.garageos.modules.customer.repository.CustomerRepository;
import com.garageos.modules.estimate.entity.Estimate;
import com.garageos.modules.estimate.repository.EstimateRepository;
import com.garageos.modules.estimateitem.entity.EstimateItem;
import com.garageos.modules.estimateitem.repository.EstimateItemRepository;
import com.garageos.modules.inventory.service.InventoryJobUsageService;
import com.garageos.modules.invoice.dto.response.InvoiceResponse;
import com.garageos.modules.invoice.entity.Invoice;
import com.garageos.modules.invoice.mapper.InvoiceMapperImpl;
import com.garageos.modules.invoice.repository.InvoiceRepository;
import com.garageos.modules.invoice.service.impl.InvoiceServiceImpl;
import com.garageos.modules.invoiceitem.entity.InvoiceItem;
import com.garageos.modules.invoiceitem.repository.InvoiceItemRepository;
import com.garageos.modules.jobcard.entity.JobCard;
import com.garageos.modules.jobcard.repository.JobCardRepository;
import com.garageos.modules.jobcard.service.JobCardService;
import com.garageos.modules.jobcard.service.JobCardWorkflowEventService;
import com.garageos.modules.jobcard.validator.JobCardStatusValidator;
import com.garageos.modules.payment.repository.PaymentRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static com.garageos.support.RevisionTestData.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Invoice cancel + replacement (V99) and the supplementary-aware invoice (V97). */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class InvoiceCancelAndReplaceTest {

    @Mock private InvoiceRepository invoiceRepository;
    @Mock private EstimateRepository estimateRepository;
    @Mock private JobCardRepository jobCardRepository;
    @Mock private InvoiceItemRepository invoiceItemRepository;
    @Mock private EstimateItemRepository estimateItemRepository;
    @Mock private JobCardService jobCardService;
    @Mock private CustomerRepository customerRepository;
    @Mock private InventoryJobUsageService inventory;
    @Mock private PaymentRepository paymentRepository;
    @Mock private JobCardWorkflowEventService events;

    private InvoiceServiceImpl service;
    private JobCard job;
    private Estimate original;
    private final List<Invoice> invoices = new ArrayList<>();
    private final List<Estimate> estimates = new ArrayList<>();

    @BeforeEach
    void setUp() {
        service = new InvoiceServiceImpl(invoiceRepository, estimateRepository, new InvoiceMapperImpl(),
                jobCardRepository, invoiceItemRepository, estimateItemRepository, new JobCardStatusValidator(),
                jobCardService, customerRepository);
        ReflectionTestUtils.setField(service, "inventoryJobUsageService", inventory);
        ReflectionTestUtils.setField(service, "paymentRepository", paymentRepository);
        ReflectionTestUtils.setField(service, "workflowEventService", events);

        job = jobCard(JobCardStatus.READY_FOR_INVOICE);
        original = estimate(1, job, EstimateType.ORIGINAL, EstimateStatus.APPROVED);
        estimates.add(original);

        when(jobCardRepository.findByJobCardNumber(job.getJobCardNumber())).thenReturn(Optional.of(job));
        when(jobCardRepository.findById(10L)).thenReturn(Optional.of(job));
        when(estimateRepository.findByJobCardId(10L)).thenReturn(Optional.of(original));
        when(estimateRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(original));
        when(estimateRepository.findStatusById(1L)).thenReturn(Optional.of(EstimateStatus.APPROVED));
        when(estimateRepository.findByJobCardIdOrderByIdAsc(10L)).thenAnswer(inv -> estimates);
        when(estimateRepository.findByJobCardIdAndEstimateTypeAndStatusInOrderByIdAsc(eq(10L), eq(EstimateType.SUPPLEMENTARY), any()))
                .thenAnswer(inv -> estimates.stream()
                        .filter(Estimate::isSupplementary)
                        .filter(e -> ((java.util.Collection<?>) inv.getArgument(2)).contains(e.getStatus()))
                        .toList());

        EstimateItem kept = item(11, original, true);
        EstimateItem declined = item(12, original, false);
        when(estimateItemRepository.findByEstimateId(1L)).thenReturn(List.of(kept, declined));

        when(invoiceRepository.findByEstimateJobCardIdOrderByIdAsc(10L)).thenAnswer(inv -> new ArrayList<>(invoices));
        when(invoiceRepository.findByEstimateJobCardId(10L)).thenCallRealMethod();
        when(invoiceRepository.existsByEstimateIdAndInvoiceStatusNot(1L, InvoiceStatus.CANCELLED))
                .thenAnswer(inv -> invoices.stream().anyMatch(i -> i.getInvoiceStatus() != InvoiceStatus.CANCELLED));
        when(invoiceRepository.findTopByEstimateJobCardGarageIdOrderByIdDesc(anyLong())).thenAnswer(inv ->
                invoices.isEmpty() ? Optional.empty() : Optional.of(invoices.get(invoices.size() - 1)));
        when(invoiceRepository.save(any(Invoice.class))).thenAnswer(inv -> {
            Invoice i = inv.getArgument(0);
            if (i.getId() == null) {
                ReflectionTestUtils.setField(i, "id", 900L + invoices.size());
                invoices.add(i);
            }
            return i;
        });
        when(invoiceRepository.findByIdForUpdate(anyLong())).thenAnswer(inv -> invoices.stream()
                .filter(i -> i.getId().equals(inv.getArgument(0))).findFirst());
        when(invoiceRepository.findById(anyLong())).thenAnswer(inv -> invoices.stream()
                .filter(i -> i.getId().equals(inv.getArgument(0))).findFirst());

        actAs(7, "MANAGER");
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private Invoice issue() {
        service.generateInvoice(job.getJobCardNumber());
        return invoices.get(invoices.size() - 1);
    }

    @Test
    void cancellingAnUnpaidInvoiceKeepsItReopensInvoicingAndRevertsInventoryOnce() {
        Invoice first = issue();
        assertThat(job.getStatus()).isEqualTo(JobCardStatus.INVOICE_GENERATED);

        InvoiceResponse cancelled = service.cancelInvoice(first.getId(), "Wrong labour rate");

        assertThat(cancelled.getInvoiceStatus()).isEqualTo("CANCELLED");
        assertThat(cancelled.getCancelReason()).isEqualTo("Wrong labour rate");
        assertThat(first.getCancelledAt()).isNotNull();
        assertThat(first.getCancelledByUserId()).isEqualTo(7L);
        assertThat(job.getStatus()).isEqualTo(JobCardStatus.READY_FOR_INVOICE);
        verify(inventory, times(1)).revertForInvoice(10L, first.getId());
        verify(events).record(eq(job), eq(WorkflowEventAction.INVOICE_CANCELLED), eq(JobCardStatus.INVOICE_GENERATED),
                eq(JobCardStatus.READY_FOR_INVOICE), eq("Wrong labour rate"), eq("INVOICE"), eq(first.getId()));

        // A second cancellation is refused and never reverts inventory again.
        assertThatThrownBy(() -> service.cancelInvoice(first.getId(), "again"))
                .hasMessageContaining("already cancelled");
        verify(inventory, times(1)).revertForInvoice(any(), any());
    }

    @Test
    void aReplacementIsANewVersionedRecordLinkedToTheCancelledOneAndConsumesOnce() {
        Invoice first = issue();
        service.cancelInvoice(first.getId(), "Customer GSTIN missing");

        Invoice replacement = issue();

        assertThat(replacement.getId()).isNotEqualTo(first.getId());
        assertThat(replacement.getReplacesInvoiceId()).isEqualTo(first.getId());
        assertThat(replacement.getVersionNumber()).isEqualTo(2);
        assertThat(first.getVersionNumber()).isEqualTo(1);
        assertThat(first.getInvoiceStatus()).isEqualTo(InvoiceStatus.CANCELLED);
        assertThat(job.getStatus()).isEqualTo(JobCardStatus.INVOICE_GENERATED);
        verify(inventory, times(1)).consumeForInvoice(10L, first.getId());
        verify(inventory, times(1)).consumeForInvoice(10L, replacement.getId());
        verify(events).record(eq(job), eq(WorkflowEventAction.REPLACEMENT_INVOICE_GENERATED), any(), any(), any(),
                eq("INVOICE"), eq(replacement.getId()));

        // The job's live invoice is the replacement; the cancelled one is history.
        assertThat(invoiceRepository.findByEstimateJobCardId(10L)).containsSame(replacement);
        assertThat(service.getInvoiceHistory(10L)).extracting(InvoiceResponse::getInvoiceStatus)
                .containsExactly("CANCELLED", "GENERATED");
    }

    @Test
    void neverTwoLivePayableInvoices() {
        issue();
        job.setStatus(JobCardStatus.READY_FOR_INVOICE);

        assertThatThrownBy(() -> service.generateInvoice(job.getJobCardNumber()))
                .isInstanceOf(BusinessException.class).hasMessageContaining("already exists");
        assertThat(invoices).hasSize(1);
    }

    @Test
    void paidOrPartiallyPaidInvoicesAreRefusedWithRefundGuidance() {
        Invoice first = issue();
        first.setPaymentStatus(PaymentStatus.PARTIALLY_PAID);

        assertThatThrownBy(() -> service.cancelInvoice(first.getId(), "x"))
                .isInstanceOf(BusinessException.class).hasMessageContaining("Use a refund or credit note");

        first.setPaymentStatus(PaymentStatus.PENDING);
        when(paymentRepository.sumAmountByInvoiceId(first.getId())).thenReturn(new BigDecimal("100"));
        assertThatThrownBy(() -> service.cancelInvoice(first.getId(), "x"))
                .hasMessageContaining("Use a refund or credit note");

        assertThat(first.getInvoiceStatus()).isEqualTo(InvoiceStatus.GENERATED);
        verify(inventory, never()).revertForInvoice(any(), any());
    }

    @Test
    void reasonIsMandatoryAndTechniciansCannotCancel() {
        Invoice first = issue();

        assertThatThrownBy(() -> service.cancelInvoice(first.getId(), "  ")).hasMessageContaining("reason");

        actAs(9, "TECHNICIAN");
        assertThatThrownBy(() -> service.cancelInvoice(first.getId(), "x")).isInstanceOf(AccessDeniedException.class);

        actAs(12, "ACCOUNTANT");
        assertThat(service.cancelInvoice(first.getId(), "Accountant correction").getInvoiceStatus())
                .isEqualTo("CANCELLED");
    }

    @Test
    void aCancelledInvoiceIsNoLongerTheJobsPayableInvoice() {
        Invoice first = issue();
        service.cancelInvoice(first.getId(), "x");

        assertThat(invoiceRepository.findByEstimateJobCardId(10L)).isEmpty();
        assertThatThrownBy(() -> service.receivePayment(job.getJobCardNumber()))
                .hasMessageContaining("Invoice not found");
    }

    @Test
    void invoiceGenerationIsBlockedWhileASupplementaryAwaitsTheCustomer() {
        estimates.add(estimate(2, job, EstimateType.SUPPLEMENTARY, EstimateStatus.WAITING_FOR_APPROVAL));

        assertThatThrownBy(() -> service.generateInvoice(job.getJobCardNumber()))
                .isInstanceOf(BusinessException.class).hasMessageContaining("awaiting the customer");
        assertThat(invoices).isEmpty();
        verify(inventory, never()).consumeForInvoice(any(), any());
    }

    @Test
    void theInvoiceBillsKeptLinesOfTheOriginalAndApprovedSupplementaryEstimatesOnlyOnce() {
        Estimate approvedExtra = estimate(2, job, EstimateType.SUPPLEMENTARY, EstimateStatus.APPROVED);
        Estimate declinedExtra = estimate(3, job, EstimateType.SUPPLEMENTARY, EstimateStatus.REJECTED);
        estimates.add(approvedExtra);
        estimates.add(declinedExtra);
        when(estimateItemRepository.findByEstimateId(2L))
                .thenReturn(List.of(item(21, approvedExtra, true), item(22, approvedExtra, false)));
        when(estimateItemRepository.findByEstimateId(3L)).thenReturn(List.of(item(31, declinedExtra, true)));

        issue();

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<InvoiceItem>> lines = ArgumentCaptor.forClass(List.class);
        verify(invoiceItemRepository).saveAll(lines.capture());
        assertThat(lines.getValue()).extracting(InvoiceItem::getDescription).containsExactly("line 11", "line 21");
        assertThat(invoices.get(0).getSubtotal()).isEqualByComparingTo("200.00");
    }
}
