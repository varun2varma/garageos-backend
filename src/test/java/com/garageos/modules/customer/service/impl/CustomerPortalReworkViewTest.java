package com.garageos.modules.customer.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.garageos.core.enums.EstimateStatus;
import com.garageos.core.enums.EstimateType;
import com.garageos.core.enums.InvoiceStatus;
import com.garageos.core.enums.JobCardStatus;
import com.garageos.core.enums.PaymentStatus;
import com.garageos.core.enums.QualityCheckStatus;
import com.garageos.core.exception.ResourceNotFoundException;
import com.garageos.modules.customer.dto.response.portal.CustomerEstimateDetailsResponse;
import com.garageos.modules.customer.dto.response.portal.CustomerInvoiceDetailsResponse;
import com.garageos.modules.customer.dto.response.portal.CustomerInvoiceResponse;
import com.garageos.modules.customer.dto.response.portal.CustomerRepairTrackingResponse;
import com.garageos.modules.customer.entity.Customer;
import com.garageos.modules.customer.mapper.CustomerPortalMapperImpl;
import com.garageos.modules.customer.repository.CustomerRepository;
import com.garageos.modules.estimate.entity.Estimate;
import com.garageos.modules.estimate.repository.EstimateRepository;
import com.garageos.modules.estimate.service.EstimateService;
import com.garageos.modules.estimateitem.service.EstimateItemService;
import com.garageos.modules.garage.entity.Garage;
import com.garageos.modules.identity.security.principal.GarageUserPrincipal;
import com.garageos.modules.invoice.entity.Invoice;
import com.garageos.modules.invoice.repository.InvoiceRepository;
import com.garageos.modules.jobcard.entity.JobCard;
import com.garageos.modules.jobcard.repository.JobCardRepository;
import com.garageos.modules.media.mapper.JobCardMediaMapper;
import com.garageos.modules.media.repository.JobCardMediaRepository;
import com.garageos.modules.media.service.MediaService;
import com.garageos.modules.qualitycheck.entity.QualityCheckAttempt;
import com.garageos.modules.qualitycheck.repository.QualityCheckAttemptRepository;
import com.garageos.modules.vehicle.entity.Vehicle;
import com.garageos.modules.vehicle.repository.VehicleRepository;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * The customer's view of a job being redone: invoice versions / replacement links (never the internal cancel
 * reason), the progress note on repair tracking, original-vs-additional totals - and that none of it opens another
 * customer's records.
 */
class CustomerPortalReworkViewTest {

    private static final String MOBILE = "9000000001";
    private static final LocalDateTime CANCELLED_AT = LocalDateTime.of(2026, 12, 17, 9, 15);

    private final CustomerRepository customerRepository = mock(CustomerRepository.class);
    private final JobCardRepository jobCardRepository = mock(JobCardRepository.class);
    private final EstimateRepository estimateRepository = mock(EstimateRepository.class);
    private final InvoiceRepository invoiceRepository = mock(InvoiceRepository.class);
    private final EstimateService estimateService = mock(EstimateService.class);
    private final EstimateItemService estimateItemService = mock(EstimateItemService.class);
    private final QualityCheckAttemptRepository attemptRepository = mock(QualityCheckAttemptRepository.class);

    private CustomerPortalServiceImpl service;

    private Customer me;
    private Customer someoneElse;
    private JobCard myJob;
    private JobCard theirJob;
    private Estimate myEstimate;
    private Invoice cancelledV1;
    private Invoice currentV2;

    @BeforeEach
    void setUp() {
        service = new CustomerPortalServiceImpl(
                customerRepository,
                mock(VehicleRepository.class),
                jobCardRepository,
                estimateRepository,
                invoiceRepository,
                new CustomerPortalMapperImpl(),
                estimateService,
                estimateItemService,
                mock(JobCardMediaRepository.class),
                mock(JobCardMediaMapper.class),
                mock(MediaService.class),
                attemptRepository);

        me = customer(1L);
        someoneElse = customer(2L);
        when(customerRepository.findByMobileNumber(MOBILE)).thenReturn(Optional.of(me));

        Garage garage = new Garage();
        garage.setId(5L);

        myJob = job(100L, "G001-JC-2026-000002", me, garage);
        theirJob = job(200L, "G001-JC-2026-000009", someoneElse, garage);

        myEstimate = estimate(10L, myJob, EstimateType.ORIGINAL, EstimateStatus.APPROVED, "8000.00");
        myEstimate.setEstimateNumber("G001-EST-2026-000002");

        cancelledV1 = invoice(50L, "G001-INV-2026-000002", 1, null, InvoiceStatus.CANCELLED, myEstimate);
        cancelledV1.setCancelReason("Advisor typed the wrong labour rate");
        cancelledV1.setCancelledAt(CANCELLED_AT);
        currentV2 = invoice(51L, "G001-INV-2026-000003", 2, 50L, InvoiceStatus.GENERATED, myEstimate);

        when(invoiceRepository.findByEstimateJobCardIdOrderByIdAsc(100L)).thenReturn(List.of(cancelledV1, currentV2));

        GarageUserPrincipal principal = new GarageUserPrincipal(77L, null, "deepa.customer", "x", "Deepa", "C",
                null, MOBILE, false, null, Set.of("CUSTOMER"), Set.of(), List.of());
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, List.of()));
    }

    @AfterEach
    void clearSecurity() {
        SecurityContextHolder.clearContext();
    }

    // ---------------------------------------------------------------- invoices

    @Test
    void invoiceList_carriesVersionAndReplacementLinks_butNoCancelReason() {
        when(invoiceRepository.findByEstimateJobCardCustomer(me)).thenReturn(List.of(cancelledV1, currentV2));

        List<CustomerInvoiceResponse> list = service.getInvoices();

        CustomerInvoiceResponse v1 = list.get(0);
        assertThat(v1.getInvoiceStatus()).isEqualTo(InvoiceStatus.CANCELLED);
        assertThat(v1.getVersionNumber()).isEqualTo(1);
        assertThat(v1.getCancelledAt()).isEqualTo(CANCELLED_AT);
        assertThat(v1.getReplacedByInvoiceId()).isEqualTo(51L);
        assertThat(v1.getReplacedByInvoiceNumber()).isEqualTo("G001-INV-2026-000003");
        assertThat(v1.getReplacedByVersionNumber()).isEqualTo(2);
        assertThat(v1.getReplacesInvoiceId()).isNull();

        CustomerInvoiceResponse v2 = list.get(1);
        assertThat(v2.getVersionNumber()).isEqualTo(2);
        assertThat(v2.getReplacesInvoiceId()).isEqualTo(50L);
        assertThat(v2.getReplacesInvoiceNumber()).isEqualTo("G001-INV-2026-000002");
        assertThat(v2.getReplacedByInvoiceId()).isNull();
        assertThat(v2.getCancelledAt()).isNull();

        // The customer DTO has no place for the internal reason at all.
        assertThat(java.util.Arrays.stream(CustomerInvoiceResponse.class.getDeclaredFields())
                .map(java.lang.reflect.Field::getName)).doesNotContain("cancelReason");
    }

    @Test
    void cancelledInvoiceDetails_saysCancelledAndReplaced_withoutTheInternalReason() {
        when(invoiceRepository.findById(50L)).thenReturn(Optional.of(cancelledV1));

        CustomerInvoiceDetailsResponse details = service.getInvoiceDetails(50L);

        assertThat(details.getInvoice().getInvoiceStatus()).isEqualTo("CANCELLED");
        assertThat(details.getInvoice().getVersionNumber()).isEqualTo(1);
        assertThat(details.getInvoice().getCancelledAt()).isEqualTo(CANCELLED_AT);
        assertThat(details.getInvoice().getCancelReason()).isNull();
        assertThat(details.getReplacedByInvoiceId()).isEqualTo(51L);
        assertThat(details.getReplacedByInvoiceNumber()).isEqualTo("G001-INV-2026-000003");
        assertThat(details.getReplacedByVersionNumber()).isEqualTo(2);
        assertThat(details.getReplacesInvoiceNumber()).isNull();
    }

    @Test
    void replacementInvoiceDetails_namesTheInvoiceItReplaces() {
        when(invoiceRepository.findById(51L)).thenReturn(Optional.of(currentV2));

        CustomerInvoiceDetailsResponse details = service.getInvoiceDetails(51L);

        assertThat(details.getInvoice().getVersionNumber()).isEqualTo(2);
        assertThat(details.getInvoice().getReplacesInvoiceId()).isEqualTo(50L);
        assertThat(details.getReplacesInvoiceNumber()).isEqualTo("G001-INV-2026-000002");
        assertThat(details.getReplacedByInvoiceId()).isNull();
        assertThat(details.getInvoice().getCancelledAt()).isNull();
    }

    @Test
    void invoiceDetail_showsTheInvoicesOwnLineSnapshot_notTodaysEstimateLines() {
        com.garageos.modules.invoiceitem.repository.InvoiceItemRepository lines =
                mock(com.garageos.modules.invoiceitem.repository.InvoiceItemRepository.class);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "invoiceItemRepository", lines);
        com.garageos.modules.invoiceitem.entity.InvoiceItem labour = new com.garageos.modules.invoiceitem.entity.InvoiceItem();
        org.springframework.test.util.ReflectionTestUtils.setField(labour, "id", 702L);
        labour.setItemType(com.garageos.core.enums.EstimateItemType.LABOUR);
        labour.setDescription("Replace rear brake shoes");
        labour.setQuantity(new BigDecimal("1"));
        labour.setUnitPrice(new BigDecimal("700.00"));
        labour.setTotalPrice(new BigDecimal("700.00"));
        com.garageos.modules.invoiceitem.entity.InvoiceItem pads = new com.garageos.modules.invoiceitem.entity.InvoiceItem();
        org.springframework.test.util.ReflectionTestUtils.setField(pads, "id", 701L);
        pads.setItemType(com.garageos.core.enums.EstimateItemType.PART);
        pads.setDescription("Brake Pads");
        pads.setQuantity(new BigDecimal("1"));
        pads.setUnitPrice(new BigDecimal("2400.00"));
        pads.setTotalPrice(new BigDecimal("2400.00"));
        when(lines.findByInvoiceId(50L)).thenReturn(List.of(labour, pads));
        when(invoiceRepository.findById(50L)).thenReturn(Optional.of(cancelledV1));

        CustomerInvoiceDetailsResponse details = service.getInvoiceDetails(50L);

        assertThat(details.getItems()).extracting(i -> i.getDescription())
                .containsExactly("Brake Pads", "Replace rear brake shoes");
        assertThat(details.getItems()).allMatch(i -> Boolean.TRUE.equals(i.getSelected()));
        assertThat(details.getItems().get(1).getItemType()).isEqualTo("LABOUR");
        verify(estimateItemService, never()).getItems(anyLong());
    }

    @Test
    void anotherCustomersInvoice_isStillNotFound_andItsHistoryIsNeverRead() {
        Estimate theirEstimate = estimate(20L, theirJob, EstimateType.ORIGINAL, EstimateStatus.APPROVED, "100.00");
        Invoice theirs = invoice(60L, "G001-INV-2026-000009", 2, 59L, InvoiceStatus.GENERATED, theirEstimate);
        when(invoiceRepository.findById(60L)).thenReturn(Optional.of(theirs));

        assertThatThrownBy(() -> service.getInvoiceDetails(60L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Invoice not found.");
        verify(invoiceRepository, never()).findByEstimateJobCardIdOrderByIdAsc(200L);
        verify(estimateItemService, never()).getItems(anyLong());
    }

    // ---------------------------------------------------------------- progress note

    @Test
    void repairTracking_carriesTheCustomerSafeProgressNote() {
        myJob.setStatus(JobCardStatus.REPAIR_IN_PROGRESS);
        when(jobCardRepository.findByJobCardNumber("G001-JC-2026-000002")).thenReturn(Optional.of(myJob));
        when(estimateRepository.findByJobCardIdOrderByIdAsc(100L)).thenReturn(List.of(myEstimate));
        when(invoiceRepository.findByEstimateJobCardIdOrderByIdAsc(100L)).thenReturn(List.of());
        QualityCheckAttempt failed = new QualityCheckAttempt();
        failed.setAttemptNumber(1);
        failed.setResult(QualityCheckStatus.FAILED);
        failed.setRemarks("Loose caliper bolt - technician Suresh");
        failed.setInspectedBy("Ravi");
        failed.setInspectedAt(LocalDateTime.of(2026, 12, 17, 8, 40));
        when(attemptRepository.findByJobCardIdOrderByAttemptNumberAsc(100L)).thenReturn(List.of(failed));

        CustomerRepairTrackingResponse tracking = service.trackRepair("G001-JC-2026-000002");

        assertThat(tracking.getProgressNote()).isNotNull();
        assertThat(tracking.getProgressNote().getCode()).isEqualTo(CustomerProgressNotes.QUALITY_REWORK_IN_PROGRESS);
        assertThat(tracking.getProgressNote().getTitle()).isEqualTo("Additional quality work in progress");
        assertThat(tracking.getProgressNote().getMessage()).doesNotContain("Suresh", "Ravi", "caliper");
    }

    @Test
    void repairTracking_ofAnotherCustomersJob_isNotFound_andNoNoteIsDerived() {
        when(jobCardRepository.findByJobCardNumber("G001-JC-2026-000009")).thenReturn(Optional.of(theirJob));

        assertThatThrownBy(() -> service.trackRepair("G001-JC-2026-000009"))
                .isInstanceOf(ResourceNotFoundException.class);
        verify(attemptRepository, never()).findByJobCardIdOrderByAttemptNumberAsc(anyLong());
    }

    // ---------------------------------------------------------------- supplementary totals

    @Test
    void supplementaryEstimate_reportsWhatWasApprovedBefore_originalPlusOtherApprovedExtras() {
        Estimate earlierExtra = estimate(11L, myJob, EstimateType.SUPPLEMENTARY, EstimateStatus.APPROVED, "1200.00");
        Estimate declinedExtra = estimate(12L, myJob, EstimateType.SUPPLEMENTARY, EstimateStatus.REJECTED, "900.00");
        Estimate thisExtra = estimate(13L, myJob, EstimateType.SUPPLEMENTARY, EstimateStatus.WAITING_FOR_APPROVAL, "2500.00");
        thisExtra.setParentEstimateId(10L);

        when(estimateRepository.findById(13L)).thenReturn(Optional.of(thisExtra));
        when(estimateRepository.findById(10L)).thenReturn(Optional.of(myEstimate));
        when(estimateRepository.findByJobCardIdOrderByIdAsc(100L))
                .thenReturn(List.of(myEstimate, earlierExtra, declinedExtra, thisExtra));

        CustomerEstimateDetailsResponse details = service.getEstimateDetails(13L);

        assertThat(details.getPreviouslyApprovedEstimateNumber()).isEqualTo("G001-EST-2026-000002");
        assertThat(details.getPreviouslyApprovedGrandTotal()).isEqualByComparingTo("9200.00");
    }

    @Test
    void ordinaryEstimate_hasNoPreviouslyApprovedTotal() {
        when(estimateRepository.findById(10L)).thenReturn(Optional.of(myEstimate));

        assertThat(service.getEstimateDetails(10L).getPreviouslyApprovedGrandTotal()).isNull();
    }

    // ---------------------------------------------------------------- fixtures

    private static Customer customer(long id) {
        Customer c = new Customer();
        c.setId(id);
        return c;
    }

    private static JobCard job(long id, String number, Customer owner, Garage garage) {
        JobCard j = new JobCard();
        j.setId(id);
        j.setJobCardNumber(number);
        j.setCustomer(owner);
        j.setGarage(garage);
        j.setStatus(JobCardStatus.INVOICE_GENERATED);
        Vehicle v = new Vehicle();
        v.setRegistrationNumber("TS09AB1234");
        j.setVehicle(v);
        return j;
    }

    private static Estimate estimate(long id, JobCard job, EstimateType type, EstimateStatus status, String total) {
        Estimate e = new Estimate();
        e.setId(id);
        e.setJobCard(job);
        e.setEstimateType(type);
        e.setStatus(status);
        e.setGrandTotal(new BigDecimal(total));
        return e;
    }

    private static Invoice invoice(long id, String number, int version, Long replaces, InvoiceStatus status,
                                   Estimate estimate) {
        Invoice i = new Invoice();
        i.setId(id);
        i.setInvoiceNumber(number);
        i.setVersionNumber(version);
        i.setReplacesInvoiceId(replaces);
        i.setInvoiceStatus(status);
        i.setPaymentStatus(PaymentStatus.PENDING);
        i.setEstimate(estimate);
        i.setSubtotal(new BigDecimal("8000.00"));
        i.setDiscount(BigDecimal.ZERO);
        i.setGst(new BigDecimal("1440.00"));
        i.setGrandTotal(new BigDecimal("9440.00"));
        i.setGeneratedAt(LocalDateTime.of(2026, 12, 17, 10, 0));
        return i;
    }
}
