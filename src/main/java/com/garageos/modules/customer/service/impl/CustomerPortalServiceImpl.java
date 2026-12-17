package com.garageos.modules.customer.service.impl;

import com.garageos.core.enums.EstimateStatus;
import com.garageos.core.enums.JobCardStatus;
import com.garageos.core.exception.ResourceNotFoundException;
import com.garageos.modules.customer.dto.request.portal.UpdateCustomerProfileRequest;
import com.garageos.modules.customer.dto.response.portal.*;
import com.garageos.modules.customer.entity.Customer;
import com.garageos.modules.customer.mapper.CustomerPortalMapper;
import com.garageos.modules.customer.repository.CustomerRepository;
import com.garageos.modules.customer.service.CustomerPortalService;
import com.garageos.modules.estimate.dto.response.EstimateResponse;
import com.garageos.modules.estimate.entity.Estimate;
import com.garageos.modules.estimate.repository.EstimateRepository;
import com.garageos.modules.estimate.service.EstimateService;
import com.garageos.modules.estimateitem.dto.response.EstimateItemResponse;
import com.garageos.modules.estimateitem.service.EstimateItemService;
import com.garageos.modules.identity.security.principal.GarageUserPrincipal;
import com.garageos.modules.invoice.dto.response.InvoiceResponse;
import com.garageos.modules.invoice.entity.Invoice;
import com.garageos.modules.invoice.repository.InvoiceRepository;
import com.garageos.modules.jobcard.entity.JobCard;
import com.garageos.modules.jobcard.repository.JobCardRepository;
import com.garageos.modules.media.dto.response.JobCardMediaResponse;
import com.garageos.modules.media.dto.response.MediaAccessResponse;
import com.garageos.modules.media.entity.JobCardMedia;
import com.garageos.modules.media.mapper.JobCardMediaMapper;
import com.garageos.modules.media.repository.JobCardMediaRepository;
import com.garageos.modules.media.service.MediaContent;
import com.garageos.modules.media.service.MediaService;
import com.garageos.modules.qualitycheck.repository.QualityCheckAttemptRepository;
import com.garageos.modules.vehicle.repository.VehicleRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CustomerPortalServiceImpl
        implements CustomerPortalService {

    /** The single progress model; optional so hand-built test instances still work. */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.garageos.modules.jobcard.progress.JobCardProgressService progressService;

    private final CustomerRepository customerRepository;

    private final VehicleRepository vehicleRepository;

    private final JobCardRepository jobCardRepository;

    private final EstimateRepository estimateRepository;

    private final InvoiceRepository invoiceRepository;

    private final CustomerPortalMapper mapper;

    private final EstimateService estimateService;

    private final EstimateItemService estimateItemService;

    private final JobCardMediaRepository jobCardMediaRepository;

    private final JobCardMediaMapper jobCardMediaMapper;

    private final MediaService mediaService;

    private final QualityCheckAttemptRepository qualityCheckAttemptRepository;

    /**
     * The invoice's own line snapshot (invoice_item). Optional field injection so hand-built test instances keep
     * working; when absent (or for legacy invoices without a snapshot) the lines are rebuilt from the estimates.
     */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.garageos.modules.invoiceitem.repository.InvoiceItemRepository invoiceItemRepository;

    private static final String VISIBILITY_CUSTOMER_VISIBLE = "CUSTOMER_VISIBLE";


    @Override
    public CustomerProfileResponse getProfile() {

        Customer customer = getCurrentCustomer();

        return mapper.toProfile(getCurrentCustomer());

    }

    @Override
    @Transactional
    public CustomerProfileResponse updateProfile(UpdateCustomerProfileRequest request) {

        Customer customer = getCurrentCustomer();

        customer.setFirstName(request.getFirstName());
        customer.setLastName(request.getLastName());
        customer.setEmail(request.getEmail());
        customer.setAddress(request.getAddress());
        customer.setCity(request.getCity());
        customer.setState(request.getState());
        customer.setPincode(request.getPincode());

        customer = customerRepository.save(customer);

        return mapper.toProfile(customer);
    }

    private Customer getCurrentCustomer() {

        GarageUserPrincipal principal =
                (GarageUserPrincipal) SecurityContextHolder
                        .getContext()
                        .getAuthentication()
                        .getPrincipal();

        return customerRepository
                .findByMobileNumber(principal.getMobile())
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Customer not found."));
    }

    @Override
    public List<CustomerVehicleResponse> getVehicles() {

        Customer customer = getCurrentCustomer();

        return vehicleRepository
                .findByCustomer(customer)
                .stream()
                .map(mapper::toVehicle)
                .toList();

    }

    @Override
    public List<CustomerJobCardResponse> getJobCards() {

        Customer customer = getCurrentCustomer();

        return jobCardRepository
                .findByCustomer(getCurrentCustomer())
                .stream()
                .map(mapper::toJobCard)
                .toList();

    }

    @Override
    public List<CustomerEstimateResponse> getEstimates() {

        Customer customer = getCurrentCustomer();

        return estimateRepository
                .findByJobCardCustomer(customer)
                .stream()
                .map(mapper::toEstimate)
                .toList();

    }


    @Override
    public List<CustomerInvoiceResponse> getInvoices() {

        Customer customer = getCurrentCustomer();

        List<Invoice> invoices = invoiceRepository.findByEstimateJobCardCustomer(customer);

        // V99 replacement links, resolved only among this customer's own invoices of the same job card.
        Map<Long, Invoice> byId = new java.util.HashMap<>();
        Map<Long, Invoice> replacementOf = new java.util.HashMap<>();
        for (Invoice invoice : invoices) {
            byId.put(invoice.getId(), invoice);
        }
        for (Invoice invoice : invoices) {
            Invoice replaced = invoice.getReplacesInvoiceId() == null ? null : byId.get(invoice.getReplacesInvoiceId());
            if (replaced != null && sameJobCard(replaced, invoice)) {
                replacementOf.put(replaced.getId(), invoice);
            }
        }

        return invoices
                .stream()
                .map(invoice -> {
                    CustomerInvoiceResponse response = mapper.toInvoice(invoice);
                    Invoice replaced = invoice.getReplacesInvoiceId() == null
                            ? null : byId.get(invoice.getReplacesInvoiceId());
                    if (replaced != null && sameJobCard(replaced, invoice)) {
                        response.setReplacesInvoiceNumber(replaced.getInvoiceNumber());
                    }
                    Invoice replacement = replacementOf.get(invoice.getId());
                    if (replacement != null) {
                        response.setReplacedByInvoiceId(replacement.getId());
                        response.setReplacedByInvoiceNumber(replacement.getInvoiceNumber());
                        response.setReplacedByVersionNumber(replacement.getVersionNumber());
                    }
                    return response;
                })
                .toList();

    }

    private static boolean sameJobCard(Invoice a, Invoice b) {
        return a.getEstimate() != null && b.getEstimate() != null
                && a.getEstimate().getJobCard() != null && b.getEstimate().getJobCard() != null
                && java.util.Objects.equals(a.getEstimate().getJobCard().getId(), b.getEstimate().getJobCard().getId());
    }

    @Override
    public CustomerInvoiceDetailsResponse getInvoiceDetails(Long invoiceId) {

        Customer customer = getCurrentCustomer();

        var invoice = invoiceRepository.findById(invoiceId)
                .orElseThrow(() ->
                        new ResourceNotFoundException("Invoice not found."));

        /*
         * Never expose an invoice just because the caller knows its ID.
         * The invoice belongs to an Estimate, which belongs to a Job Card,
         * which belongs to the Customer.
         */
        if (!invoice.getEstimate()
                .getJobCard()
                .getCustomer()
                .getId()
                .equals(customer.getId())) {

            throw new ResourceNotFoundException("Invoice not found.");
        }

        Long estimateId = invoice.getEstimate().getId();

        InvoiceResponse invoiceResponse =
                InvoiceResponse.builder()
                        .id(invoice.getId())
                        .invoiceNumber(invoice.getInvoiceNumber())
                        .estimateId(estimateId)
                        .estimateNumber(invoice.getEstimate().getEstimateNumber())
                        .invoiceStatus(invoice.getInvoiceStatus().name())
                        .paymentStatus(invoice.getPaymentStatus().name())
                        .subtotal(invoice.getSubtotal())
                        .discount(invoice.getDiscount())
                        .gst(invoice.getGst())
                        .grandTotal(invoice.getGrandTotal())
                        .remarks(invoice.getRemarks())
                        .generatedAt(invoice.getGeneratedAt())
                        // V99 versioning for the customer: whether this document is cancelled / replaced. The
                        // internal cancel reason (staff text) is deliberately NOT copied.
                        .versionNumber(invoice.getVersionNumber())
                        .replacesInvoiceId(invoice.getReplacesInvoiceId())
                        .cancelledAt(invoice.getCancelledAt())
                        .build();

        // Replacement links, looked up only within this (already ownership-checked) invoice's own job card.
        String replacesInvoiceNumber = null;
        Invoice replacedBy = null;
        for (Invoice other : invoiceRepository.findByEstimateJobCardIdOrderByIdAsc(
                invoice.getEstimate().getJobCard().getId())) {
            if (other.getId().equals(invoice.getReplacesInvoiceId())) {
                replacesInvoiceNumber = other.getInvoiceNumber();
            }
            if (invoice.getId().equals(other.getReplacesInvoiceId())) {
                replacedBy = other;
            }
        }

        // Invoice Source of Truth: the lines snapshotted when this invoice was issued, so a cancelled version keeps
        // its own lines and a replacement shows what it actually bills. Legacy invoices without a snapshot fall back
        // to the estimate lines below.
        List<EstimateItemResponse> snapshot = invoiceSnapshotLines(invoice.getId());
        if (!snapshot.isEmpty()) {
            return CustomerInvoiceDetailsResponse.builder()
                    .invoice(invoiceResponse)
                    .garageId(invoice.getEstimate().getJobCard().getGarage().getId())
                    .jobCardNumber(invoice.getEstimate().getJobCard().getJobCardNumber())
                    .items(snapshot)
                    .replacesInvoiceNumber(replacesInvoiceNumber)
                    .replacedByInvoiceId(replacedBy == null ? null : replacedBy.getId())
                    .replacedByInvoiceNumber(replacedBy == null ? null : replacedBy.getInvoiceNumber())
                    .replacedByVersionNumber(replacedBy == null ? null : replacedBy.getVersionNumber())
                    .build();
        }

        // Legacy fallback: only items the customer kept selected
        // are billable. Items the customer removed from the estimate
        // (selected=false) must never reappear on the invoice view.
        List<EstimateItemResponse> items =
                new java.util.ArrayList<>(estimateItemService.getItems(estimateId)
                        .stream()
                        .filter(item -> !Boolean.FALSE.equals(item.getSelected()))
                        .toList());

        // V97: the invoice also bills the kept lines of every APPROVED supplementary estimate of the job.
        for (Estimate other : estimateRepository.findByJobCardIdOrderByIdAsc(
                invoice.getEstimate().getJobCard().getId())) {
            if (other.isSupplementary() && other.getStatus() == EstimateStatus.APPROVED) {
                estimateItemService.getItems(other.getId())
                        .stream()
                        .filter(item -> !Boolean.FALSE.equals(item.getSelected()))
                        .forEach(items::add);
            }
        }

        return CustomerInvoiceDetailsResponse.builder()
                .invoice(invoiceResponse)
                .garageId(invoice.getEstimate().getJobCard().getGarage().getId())
                .jobCardNumber(
                        invoice.getEstimate()
                                .getJobCard()
                                .getJobCardNumber()
                )
                .items(items)
                .replacesInvoiceNumber(replacesInvoiceNumber)
                .replacedByInvoiceId(replacedBy == null ? null : replacedBy.getId())
                .replacedByInvoiceNumber(replacedBy == null ? null : replacedBy.getInvoiceNumber())
                .replacedByVersionNumber(replacedBy == null ? null : replacedBy.getVersionNumber())
                .build();
    }

    @Override
    public CustomerDashboardResponse getDashboard() {

        Customer customer = getCurrentCustomer();

        return CustomerDashboardResponse.builder()
                .vehicleCount(
                        vehicleRepository.countByCustomer(customer))
                .activeJobCount(
                        jobCardRepository.countByCustomer(customer))
                .pendingEstimateCount(
                        estimateRepository.countByJobCardCustomer(customer))
                .pendingInvoiceCount(
                        invoiceRepository.countByEstimateJobCardCustomer(customer))
                .build();


    }

    /**
     * Corrective fix: this method previously hardcoded
     * inspectionCompleted=true unconditionally, aliased estimateApproved
     * to "an estimate row exists" (true as soon as an estimate is merely
     * prepared, before the customer ever approves it), and hardcoded
     * repairCompleted/qualityChecked/paymentCompleted to false forever —
     * so the customer's own repair-tracking screen could never show those
     * three milestones as done no matter how far the job actually
     * progressed. Confirmed live: a job that had genuinely reached
     * READY_FOR_DELIVERY (repaired, QC passed, invoiced, paid) still
     * reported repairCompleted=false and qualityChecked=false to the
     * customer. Every milestone here is now derived from the JobCard's
     * real status, using the same canonical lifecycle
     * JobCardStatusValidator already encodes — "has the job reached at
     * least this point" — plus the actual Estimate.status for approval,
     * which is the one milestone with a more precise source than the
     * JobCard status string alone.
     */
    private static final Map<JobCardStatus, Integer> LIFECYCLE_RANK = Map.ofEntries(
            Map.entry(JobCardStatus.OPEN, 0),
            Map.entry(JobCardStatus.INSPECTION_PENDING, 1),
            Map.entry(JobCardStatus.INSPECTION_COMPLETED, 2),
            Map.entry(JobCardStatus.ESTIMATE_PENDING, 3),
            Map.entry(JobCardStatus.WAITING_FOR_APPROVAL, 4),
            Map.entry(JobCardStatus.ESTIMATE_APPROVED, 5),   // legacy synonym, see JobCardStatusValidator
            Map.entry(JobCardStatus.REPAIR_PENDING, 5),
            Map.entry(JobCardStatus.REPAIR_IN_PROGRESS, 6),
            Map.entry(JobCardStatus.REPAIR_COMPLETED, 7),
            Map.entry(JobCardStatus.WORK_COMPLETED, 7),      // legacy synonym
            Map.entry(JobCardStatus.QUALITY_CHECK, 7),       // legacy synonym (mid-QC, repair already done)
            Map.entry(JobCardStatus.READY_FOR_INVOICE, 8),
            Map.entry(JobCardStatus.INVOICE_GENERATED, 9),
            Map.entry(JobCardStatus.INVOICED, 9),            // legacy synonym
            Map.entry(JobCardStatus.PAYMENT_PENDING, 9),     // legacy synonym
            Map.entry(JobCardStatus.PAYMENT_COMPLETED, 10),
            Map.entry(JobCardStatus.READY_FOR_DELIVERY, 10),
            Map.entry(JobCardStatus.DELIVERED, 11),
            Map.entry(JobCardStatus.CLOSED, 12),
            Map.entry(JobCardStatus.CANCELLED, -1)
    );

    private static boolean reached(JobCardStatus current, JobCardStatus milestone) {
        return LIFECYCLE_RANK.getOrDefault(current, -1) >= LIFECYCLE_RANK.get(milestone);
    }

    @Override
    public CustomerRepairTrackingResponse trackRepair(String jobCardNumber) {

        Customer customer = getCurrentCustomer();

        JobCard jobCard =
                jobCardRepository.findByJobCardNumber(jobCardNumber)
                        .orElseThrow(() ->
                                new ResourceNotFoundException("Job Card not found."));

        if (!jobCard.getCustomer().getId().equals(customer.getId())) {
            throw new ResourceNotFoundException("Job Card not found.");
        }

        JobCardStatus status = jobCard.getStatus();

        var estimate = estimateRepository.findByJobCardId(jobCard.getId());
        boolean estimatePrepared = estimate.isPresent();
        boolean estimateApproved = estimate
                .map(e -> e.getStatus() == EstimateStatus.APPROVED)
                .orElse(false);

        var invoice = invoiceRepository.findByEstimateJobCardId(jobCard.getId());
        boolean invoiceGenerated = invoice.isPresent();

        return CustomerRepairTrackingResponse.builder()
                .jobCardId(jobCard.getId())
                .jobCardNumber(jobCard.getJobCardNumber())
                .registrationNumber(jobCard.getVehicle().getRegistrationNumber())
                .status(jobCard.getStatus())
                .progress(progressService == null ? null : progressService.progressOf(jobCard).percent())
                .serviceDate(jobCard.getServiceDate())
                .estimatedDeliveryDate(jobCard.getEstimatedDeliveryDate())

                .inspectionCompleted(reached(status, JobCardStatus.INSPECTION_COMPLETED))
                .estimatePrepared(estimatePrepared)
                .estimateApproved(estimateApproved)
                .repairCompleted(reached(status, JobCardStatus.REPAIR_COMPLETED))
                .qualityChecked(reached(status, JobCardStatus.READY_FOR_INVOICE))
                .invoiceGenerated(invoiceGenerated)
                .paymentCompleted(reached(status, JobCardStatus.PAYMENT_COMPLETED))

                // ids are only ever those of this (already ownership-checked) job card
                .estimateId(estimate.map(e -> e.getId()).orElse(null))
                .invoiceId(invoice.map(i -> i.getId()).orElse(null))
                .invoiceStatus(invoice.map(i -> i.getInvoiceStatus() == null ? null : i.getInvoiceStatus().name()).orElse(null))
                .invoicePaymentStatus(invoice.map(i -> i.getPaymentStatus() == null ? null : i.getPaymentStatus().name()).orElse(null))
                .invoicePdfAvailable(invoice.map(i -> i.getPaymentStatus() == com.garageos.core.enums.PaymentStatus.PAID).orElse(false))

                // Customer-safe "current update" during rework, derived from this job card's own records.
                .progressNote(CustomerProgressNotes.resolve(
                        status,
                        jobCard.getUpdatedAt(),
                        estimateRepository.findByJobCardIdOrderByIdAsc(jobCard.getId()),
                        invoiceRepository.findByEstimateJobCardIdOrderByIdAsc(jobCard.getId()),
                        qualityCheckAttemptRepository == null
                                ? List.of()
                                : qualityCheckAttemptRepository.findByJobCardIdOrderByAttemptNumberAsc(jobCard.getId())))

                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public CustomerEstimateDetailsResponse getEstimateDetails(
            Long estimateId) {

        Customer customer = getCurrentCustomer();

        Estimate estimateEntity =
                estimateRepository.findById(estimateId)
                        .orElseThrow(() ->
                                new ResourceNotFoundException(
                                        "Estimate not found."));

        if (!estimateEntity.getJobCard().getCustomer().getId()
                .equals(customer.getId())) {
            throw new ResourceNotFoundException(
                    "Estimate not found.");
        }

        EstimateResponse estimate =
                estimateService.getEstimate(
                        estimateId
                );

        List<EstimateItemResponse> items =
                estimateItemService.getItems(
                        estimateId
                );

        List<EstimateItemResponse> previouslyApproved = List.of();
        String previousNumber = null;
        java.math.BigDecimal previouslyApprovedTotal = null;

        if (estimateEntity.isSupplementary() && estimateEntity.getParentEstimateId() != null) {
            var parent = estimateRepository.findById(estimateEntity.getParentEstimateId()).orElse(null);
            if (parent != null && parent.getJobCard().getId().equals(estimateEntity.getJobCard().getId())) {
                previousNumber = parent.getEstimateNumber();
                previouslyApproved = estimateItemService.getItems(parent.getId())
                        .stream()
                        .filter(item -> !Boolean.FALSE.equals(item.getSelected()))
                        .toList();

                // Approved so far on this job: the original plus every OTHER approved additional estimate.
                previouslyApprovedTotal = parent.getGrandTotal() == null ? java.math.BigDecimal.ZERO : parent.getGrandTotal();
                for (Estimate other : estimateRepository.findByJobCardIdOrderByIdAsc(estimateEntity.getJobCard().getId())) {
                    if (other.isSupplementary() && other.getStatus() == EstimateStatus.APPROVED
                            && !other.getId().equals(estimateEntity.getId()) && other.getGrandTotal() != null) {
                        previouslyApprovedTotal = previouslyApprovedTotal.add(other.getGrandTotal());
                    }
                }
            }
        }

        return CustomerEstimateDetailsResponse.builder()
                .estimate(estimate)
                .garageId(estimateEntity.getJobCard().getGarage().getId())
                .items(items)
                .previouslyApprovedItems(previouslyApproved)
                .previouslyApprovedEstimateNumber(previousNumber)
                .previouslyApprovedGrandTotal(previouslyApprovedTotal)
                .build();

    }

    @Override
    public List<JobCardMediaResponse> getJobCardMedia(
            String jobCardNumber) {

        JobCard jobCard =
                ownedJobCard(jobCardNumber);

        List<JobCardMedia> media =
                jobCardMediaRepository
                        .findByJobCardIdAndVisibilityOrderByCreatedAtAsc(
                                jobCard.getId(),
                                VISIBILITY_CUSTOMER_VISIBLE
                        );

        // Customer-specific mapping: excludes uploadedBy (internal employee
        // user id) and lastError (internal diagnostic text), neither of
        // which a customer needs — mirrors the same "narrower DTO for a
        // narrower audience" pattern already used for the employee-only
        // JobCardMediaAuditResponse.
        return jobCardMediaMapper.toCustomerResponseList(media);
    }

    @Override
    public MediaContent getJobCardMediaContent(
            String jobCardNumber,
            Long mediaId) {

        JobCardMedia media = ownedCustomerVisibleMedia(jobCardNumber, mediaId);

        return mediaService.downloadContent(media);
    }

    @Override
    public MediaAccessResponse getJobCardMediaAccess(
            String jobCardNumber,
            Long mediaId,
            String variant) {

        JobCardMedia media = ownedCustomerVisibleMedia(jobCardNumber, mediaId);

        return mediaService.resolvePlaybackAccess(media, variant);
    }

    /**
     * Shared authorization for both {@link #getJobCardMediaContent} and
     * {@link #getJobCardMediaAccess}: the media id must belong to a job card
     * this customer owns, and must be {@code CUSTOMER_VISIBLE}, even if it
     * belongs to an owned job card. Never trust mediaId alone.
     */
    private JobCardMedia ownedCustomerVisibleMedia(String jobCardNumber, Long mediaId) {

        JobCard jobCard =
                ownedJobCard(jobCardNumber);

        JobCardMedia media =
                jobCardMediaRepository.findById(mediaId)
                        .orElseThrow(() ->
                                new ResourceNotFoundException(
                                        "Media not found with id : " + mediaId));

        if (!jobCard.getId().equals(media.getJobCardId())
                || !VISIBILITY_CUSTOMER_VISIBLE.equals(media.getVisibility())) {

            throw new ResourceNotFoundException(
                    "Media not found with id : " + mediaId);
        }

        return media;
    }

    /**
     * Resolves a Job Card by number and verifies it belongs to the
     * currently authenticated customer, throwing the same
     * ResourceNotFoundException {@link #trackRepair} already throws on a
     * mismatch (never revealing that the job card exists but belongs to
     * someone else).
     */
    private JobCard ownedJobCard(String jobCardNumber) {

        Customer customer = getCurrentCustomer();

        JobCard jobCard =
                jobCardRepository.findByJobCardNumber(jobCardNumber)
                        .orElseThrow(() ->
                                new ResourceNotFoundException("Job Card not found."));

        if (!jobCard.getCustomer().getId().equals(customer.getId())) {
            throw new ResourceNotFoundException("Job Card not found.");
        }

        return jobCard;
    }


    /** The invoice_item snapshot of an invoice, in line order, shaped like estimate lines for the existing client. */
    private List<EstimateItemResponse> invoiceSnapshotLines(Long invoiceId) {
        if (invoiceItemRepository == null) return List.of();
        return invoiceItemRepository.findByInvoiceId(invoiceId).stream()
                .sorted(java.util.Comparator.comparing(com.garageos.modules.invoiceitem.entity.InvoiceItem::getId))
                .map(line -> EstimateItemResponse.builder()
                        .id(line.getId())
                        .complaintId(line.getComplaint() == null ? null : line.getComplaint().getId())
                        .itemType(line.getItemType() == null ? null : line.getItemType().name())
                        .description(line.getDescription())
                        .quantity(line.getQuantity())
                        .unitPrice(line.getUnitPrice())
                        .totalPrice(line.getTotalPrice())
                        .selected(Boolean.TRUE)
                        .catalogItemId(line.getCatalogItemId())
                        .unit(line.getUnit())
                        .hsnSacCode(line.getHsnSacCode())
                        .gstRatePercent(line.getGstRatePercent())
                        .build())
                .toList();
    }
}