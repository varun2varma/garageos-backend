package com.garageos.modules.estimate.service.impl;

import com.garageos.core.enums.*;
import com.garageos.core.enums.identity.RoleCode;
import com.garageos.core.exception.BusinessException;
import com.garageos.core.exception.ResourceNotFoundException;
import com.garageos.core.util.EstimateNumberGenerator;
import com.garageos.modules.customer.entity.Customer;
import com.garageos.modules.customer.repository.CustomerRepository;
import com.garageos.modules.estimate.dto.request.CreateEstimateRequest;
import com.garageos.modules.estimate.dto.request.CreateSupplementaryEstimateRequest;
import com.garageos.modules.estimate.dto.response.EstimateResponse;
import com.garageos.modules.estimate.entity.Estimate;
import com.garageos.modules.estimate.mapper.EstimateMapper;
import com.garageos.modules.estimate.repository.EstimateRepository;
import com.garageos.modules.estimate.service.EstimateService;
import com.garageos.modules.estimateitem.entity.EstimateItem;
import com.garageos.modules.estimateitem.repository.EstimateItemRepository;
import com.garageos.modules.identity.security.principal.GarageUserPrincipal;
import com.garageos.modules.inspection.entity.Inspection;
import com.garageos.modules.inspection.repository.InspectionRepository;
import com.garageos.modules.inspectionfinding.entity.InspectionFinding;
import com.garageos.modules.inspectionfinding.repository.InspectionFindingRepository;
import com.garageos.modules.inspectionmaster.entity.InspectionMasterItem;
import com.garageos.modules.jobcard.entity.JobCard;
import com.garageos.modules.jobcard.repository.JobCardRepository;
import com.garageos.modules.jobcard.service.JobCardWorkflowEventService;
import com.garageos.modules.jobcard.validator.JobCardStatusValidator;
import com.garageos.modules.estimateitem.tax.EstimateTotalsCalculator;
import com.garageos.modules.repairtask.service.RepairTaskService;

import lombok.RequiredArgsConstructor;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import com.garageos.modules.notification.event.NotificationEventPublisher;
import com.garageos.core.enums.notification.NotificationEventType;
import com.garageos.modules.notification.event.NotificationEvents;
import org.springframework.beans.factory.annotation.Autowired;

@Service
@RequiredArgsConstructor
public class EstimateServiceImpl implements EstimateService {

    @Autowired(required = false)
    private NotificationEventPublisher notificationEventPublisher;

    /** Field-injected so existing constructor-built tests are unaffected. */
    @Autowired
    private com.garageos.core.security.GarageScope garageScope;

    /** Field-injected so existing constructor-built tests are unaffected. */
    @Autowired(required = false)
    private com.garageos.modules.invoice.repository.InvoiceRepository invoiceRepository;

    /** Revision history (V97). Field-injected and optional so existing constructor-built tests are unaffected. */
    @Autowired(required = false)
    private JobCardWorkflowEventService workflowEventService;

    /** Totals of a copied revision. Field-injected and optional, like the collaborators above. */
    @Autowired(required = false)
    private EstimateTotalsCalculator totalsCalculator;

    /** An estimate that is still being prepared or is waiting for the customer. */
    static final java.util.Set<EstimateStatus> OPEN_STATUSES = java.util.EnumSet.of(
            EstimateStatus.DRAFT,
            EstimateStatus.SENT_FOR_APPROVAL,
            EstimateStatus.WAITING_FOR_APPROVAL);

    /**
     * Job stages in which additional (supplementary) work may be estimated: after the original estimate was approved
     * and before the job is invoiced.
     */
    static final java.util.Set<JobCardStatus> SUPPLEMENTARY_STAGES = java.util.EnumSet.of(
            JobCardStatus.REPAIR_PENDING,
            JobCardStatus.REPAIR_IN_PROGRESS,
            JobCardStatus.REPAIR_COMPLETED,
            JobCardStatus.QUALITY_CHECK,
            JobCardStatus.READY_FOR_INVOICE);

    /** Stages an approved supplementary estimate sends back to repair (its new work has not been done yet). */
    private static final java.util.Set<JobCardStatus> BACK_TO_REPAIR_ON_SUPPLEMENTARY = java.util.EnumSet.of(
            JobCardStatus.REPAIR_COMPLETED,
            JobCardStatus.QUALITY_CHECK,
            JobCardStatus.READY_FOR_INVOICE);

    private final EstimateRepository estimateRepository;
    private final JobCardRepository jobCardRepository;
    private final EstimateMapper estimateMapper;
    private final InspectionRepository inspectionRepository;
    private final EstimateItemRepository estimateItemRepository;
    private final InspectionFindingRepository inspectionFindingRepository;
    private final RepairTaskService repairTaskService;
    private final CustomerRepository customerRepository;
    private final JobCardStatusValidator statusValidator;

    @Override
    public EstimateResponse createEstimate(CreateEstimateRequest request) {

        JobCard jobCard = jobCardRepository.findById(request.getJobCardId())
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Job Card not found with id : "
                                        + request.getJobCardId()));

        requireNoActivePrimaryEstimate(jobCard);

        Long garageId = jobCard.getGarage().getId();

        Optional<Estimate> latestEstimate =
                estimateRepository
                        .findTopByJobCardGarageIdOrderByIdDesc(garageId);

        String estimateNumber =
                EstimateNumberGenerator.generate(
                        jobCard.getGarage().getGarageCode(),
                        latestEstimate
                                .map(Estimate::getEstimateNumber)
                                .orElse(null));

        Estimate estimate = estimateMapper.toEntity(request);

        estimate.setEstimateNumber(estimateNumber);
        estimate.setJobCard(jobCard);
        estimate.setStatus(EstimateStatus.DRAFT);
        // D11: who prepared it (the preparer, not the approver).
        estimate.setGeneratedByUserId(com.garageos.core.security.CurrentActor.userIdOrNull());

        estimate.setSubtotal(BigDecimal.ZERO);
        estimate.setDiscount(BigDecimal.ZERO);
        estimate.setGst(BigDecimal.ZERO);
        estimate.setGrandTotal(BigDecimal.ZERO);

        estimate = estimateRepository.save(estimate);

        return estimateMapper.toResponse(estimate);
    }

    @Override
    public EstimateResponse getEstimate(Long id) {

        Estimate estimate = estimateRepository.findById(id)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Estimate not found with id : " + id));

        requireAccessible(estimate);

        return estimateMapper.toResponse(estimate);
    }

    /**
     * Write access: unrestricted (platform admin) or staff of the job card's garage (an Owner's other garages
     * included, through {@link GarageScope}). Never a customer. Anyone else gets the usual not-found.
     */
    private void requireStaffAccess(JobCard jobCard, String notFoundMessage) {

        com.garageos.modules.identity.security.principal.GarageUserPrincipal principal =
                garageScope.principal();

        if (garageScope.isUnrestricted(principal)) {
            return;
        }

        if (jobCard == null
                || jobCard.getGarage() == null
                || !garageScope.canAccessGarage(principal, jobCard.getGarage().getId())) {
            throw new ResourceNotFoundException(notFoundMessage);
        }
    }

    /** Staff of the estimate garage (or owner of it), or the customer it belongs to. */
    private void requireAccessible(Estimate estimate) {

        com.garageos.modules.identity.security.principal.GarageUserPrincipal principal =
                garageScope.principal();

        if (garageScope.isUnrestricted(principal)) {
            return;
        }

        JobCard jobCard = estimate.getJobCard();

        boolean staffAllowed = jobCard != null
                && jobCard.getGarage() != null
                && garageScope.canAccessGarage(principal, jobCard.getGarage().getId());

        boolean ownCustomer = jobCard != null
                && jobCard.getCustomer() != null
                && principal.getMobile() != null
                && principal.getMobile().equals(jobCard.getCustomer().getMobileNumber());

        if (!staffAllowed && !ownCustomer) {
            throw new ResourceNotFoundException(
                    "Estimate not found with id : " + estimate.getId());
        }
    }

    @Override
    public List<EstimateResponse> getAllEstimates() {

        com.garageos.modules.identity.security.principal.GarageUserPrincipal principal =
                garageScope.principal();

        List<Estimate> estimates;

        if (garageScope.isUnrestricted(principal)) {
            estimates = estimateRepository.findAll();
        } else if (garageScope.isCustomerOnly(principal)) {
            estimates = principal.getMobile() == null
                    ? List.of()
                    : estimateRepository.findByJobCardCustomerMobileNumber(principal.getMobile());
        } else {
            java.util.Set<Long> garageIds = garageScope.allowedGarageIds(principal);
            estimates = garageIds.isEmpty()
                    ? List.of()
                    : estimateRepository.findByJobCardGarageIdIn(garageIds);
        }

        return estimates.stream()
                .map(estimateMapper::toResponse)
                .toList();
    }

    /**
     * The JobCard transition to WAITING_FOR_APPROVAL only fires when the
     * JobCard is actually at ESTIMATE_PENDING — i.e. this specific update
     * is the one finishing an estimate draft and sending it for customer
     * approval, not an arbitrary later edit to an estimate whose JobCard
     * has already moved past that point. Previously this method mutated
     * a JobCard entity that was never re-saved (no @Transactional, no
     * explicit save), so the write was effectively lost; it is now
     * explicit and persisted.
     */
    @Override
    @Transactional
    public EstimateResponse updateEstimate(
            Long id,
            CreateEstimateRequest request) {

        requireEstimateEditorRole();

        // Lock-first: the status read below can never be a stale pre-lock copy of a concurrent approval.
        Estimate estimate = estimateRepository.findByIdForUpdate(id)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Estimate not found with id : " + id));

        requireStaffAccess(estimate.getJobCard(), "Estimate not found with id : " + id);

        requireNotFinal(estimate);

        JobCard jobCard = jobCardRepository.findById(request.getJobCardId())
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Job Card not found with id : "
                                        + request.getJobCardId()));

        // The job card the estimate is (re)linked to must also be one this caller may work on.
        requireStaffAccess(jobCard, "Job Card not found with id : " + request.getJobCardId());

        // An estimate belongs to one job card for its whole life; relinking would move priced work (and its
        // approval) between customers' jobs.
        if (!estimate.getJobCard().getId().equals(request.getJobCardId())) {
            throw new BusinessException(
                    "An estimate cannot be moved to a different job card.");
        }

        if (jobCard.getStatus() == JobCardStatus.ESTIMATE_PENDING) {

            statusValidator.validate(
                    jobCard.getStatus(),
                    JobCardStatus.WAITING_FOR_APPROVAL
            );

            jobCard.setStatus(JobCardStatus.WAITING_FOR_APPROVAL);

            NotificationEvents.publishJobCardEvent(notificationEventPublisher,
                    NotificationEventType.ESTIMATE_READY_FOR_APPROVAL, jobCard, estimate.getId(),
                    System.currentTimeMillis());

            jobCardRepository.save(jobCard);
        }

        estimateMapper.updateEntity(request, estimate);

        estimate.setJobCard(jobCard);

        estimate = estimateRepository.save(estimate);

        // Sending a supplementary estimate to the customer: the job card does not change stage (its repair / QC
        // continues), the customer is notified that additional work needs their decision.
        if (estimate.isSupplementary()) {
            NotificationEvents.publishJobCardEvent(notificationEventPublisher,
                    NotificationEventType.ESTIMATE_READY_FOR_APPROVAL, jobCard, estimate.getId(),
                    System.currentTimeMillis());
            recordEvent(jobCard, WorkflowEventAction.SUPPLEMENTARY_ESTIMATE_SENT, jobCard.getStatus(),
                    jobCard.getStatus(), estimate.getRevisionReason(), estimate.getId());
        }

        return estimateMapper.toResponse(estimate);
    }

    @Override
    @Transactional
    public void deleteEstimate(Long id) {

        requireEstimateEditorRole();

        Estimate estimate = estimateRepository.findByIdForUpdate(id)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Estimate not found with id : " + id));

        requireStaffAccess(estimate.getJobCard(), "Estimate not found with id : " + id);

        requireNotFinal(estimate);

        // A revision replaced (superseded) the version before it; deleting it would leave the job with no usable
        // estimate. Edit it instead.
        if (estimate.getEstimateType() == EstimateType.REVISION) {
            throw new BusinessException(
                    "An estimate revision cannot be deleted. Edit its items instead.");
        }

        estimateRepository.delete(estimate);
    }

    /**
     * Estimate-level edits are for the roles that prepare estimates (the same set as the guided workflow's
     * operational roles). Enforced here as well as on the controller so a future caller cannot bypass it.
     */
    private void requireEstimateEditorRole() {

        GarageUserPrincipal principal = garageScope.principal();

        boolean allowed = garageScope.hasRole(principal, RoleCode.OWNER)
                || garageScope.hasRole(principal, RoleCode.MANAGER)
                || garageScope.hasRole(principal, RoleCode.SERVICE_ADVISOR);

        if (!allowed) {
            throw new org.springframework.security.access.AccessDeniedException(
                    "You are not allowed to change estimates.");
        }
    }

    /**
     * An approved estimate is the customer's agreed price and the basis of the repair tasks and the invoice, so it is
     * never rewritten or deleted in place; an estimate that already has an invoice is financial history.
     */
    private void requireNotFinal(Estimate estimate) {

        if (estimate.getStatus() == EstimateStatus.APPROVED) {
            throw new BusinessException(
                    "This estimate has already been approved and can no longer be changed.");
        }

        if (estimate.getStatus() == EstimateStatus.SUPERSEDED) {
            throw new BusinessException(
                    "This estimate has been replaced by a newer revision and can no longer be changed.");
        }

        if (invoiceRepository != null && invoiceRepository.existsByEstimateId(estimate.getId())) {
            throw new BusinessException(
                    "This estimate already has an invoice and can no longer be changed.");
        }
    }

    /**
     * PUT /estimates/{id}/approve and /reject are the estimate-approval
     * endpoints the customer portal (legacy JS and Flutter) actually calls.
     * No live employee UI calls this pair (the employee approval path goes
     * through ServiceWorkflowController instead), so this hotfix scopes
     * access to the authenticated customer who owns the estimate's job
     * card only. Every failure branch throws the identical not-found
     * response so a caller cannot distinguish "no such estimate" from
     * "exists, but isn't yours" — mirroring ownedJobCard()'s existing
     * not-found-over-forbidden convention in CustomerPortalServiceImpl.
     */
    private Estimate getOwnedCustomerEstimate(Long id) {

        // Row lock taken before the estimate is read: approval and rejection are lifecycle decisions that must see
        // the committed state and serialise with line edits, invoice issuance and classification correction.
        Estimate estimate = estimateRepository.findByIdForUpdate(id)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Estimate not found with id : " + id));

        GarageUserPrincipal principal =
                (GarageUserPrincipal) SecurityContextHolder
                        .getContext()
                        .getAuthentication()
                        .getPrincipal();

        if (!principal.getRoles().contains(RoleCode.CUSTOMER.name())) {
            throw new ResourceNotFoundException(
                    "Estimate not found with id : " + id);
        }

        Customer customer = customerRepository
                .findByMobileNumber(principal.getMobile())
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Estimate not found with id : " + id));

        if (!estimate.getJobCard().getCustomer().getId()
                .equals(customer.getId())) {
            throw new ResourceNotFoundException(
                    "Estimate not found with id : " + id);
        }

        return estimate;
    }

    /**
     * Canonical estimate-approval domain operation. Every approval entry
     * point (customer PUT /estimates/{id}/approve, the employee workflow
     * POST /workflow/{jobCardNumber}/estimate/approve, and the JobCard
     * controller's POST /jobcards/{jobCardNumber}/estimate/approve, which
     * now delegates here via JobCardServiceImpl) converges on this method:
     * approve the Estimate, create the RepairTasks it authorizes, and
     * move the JobCard directly to REPAIR_PENDING — never the legacy
     * ESTIMATE_APPROVED state. Caller authorization/ownership is the
     * responsibility of each entry point before this is invoked (the
     * customer path's ownership check lives in getOwnedCustomerEstimate;
     * the employee workflow path's role check lives at its controller
     * layer per the existing MANAGER-only behavior).
     */
    private EstimateResponse approveEstimateCanonical(Estimate estimate) {

        if (estimate.getStatus() == EstimateStatus.APPROVED) {
            throw new BusinessException(
                    "Estimate is already approved.");
        }

        if (estimate.getStatus() == EstimateStatus.SUPERSEDED) {
            throw new BusinessException(
                    "This estimate has been replaced by a newer revision. Please review the latest estimate.");
        }

        if (estimate.isSupplementary()) {
            return decideSupplementary(estimate);
        }

        estimate.setStatus(EstimateStatus.APPROVED);

        repairTaskService.createRepairTasks(estimate);

        JobCard jobCard = estimate.getJobCard();

        statusValidator.validate(
                jobCard.getStatus(),
                JobCardStatus.REPAIR_PENDING
        );

        jobCard.setStatus(JobCardStatus.REPAIR_PENDING);

        NotificationEvents.publishJobCardEvent(notificationEventPublisher,
                NotificationEventType.ESTIMATE_APPROVED, jobCard, estimate.getId(),
                System.currentTimeMillis());

        jobCardRepository.save(jobCard);

        estimate = estimateRepository.save(estimate);

        return estimateMapper.toResponse(estimate);
    }

    @Override
    @Transactional
    public EstimateResponse approveEstimate(Long id) {

        Estimate estimate = getOwnedCustomerEstimate(id);

        return approveEstimateCanonical(estimate);
    }

    @Override
    @Transactional
    public EstimateResponse rejectEstimate(Long id) {

        Estimate estimate = getOwnedCustomerEstimate(id);

        if (estimate.getStatus() == EstimateStatus.REJECTED) {
            throw new BusinessException(
                    "Estimate is already rejected.");
        }

        // An approved estimate is the agreed price behind the repair tasks (and possibly an invoice): it can never be
        // turned into a rejection afterwards. Additional work goes through a supplementary estimate instead.
        if (estimate.getStatus() == EstimateStatus.APPROVED) {
            throw new BusinessException(
                    "This estimate has already been approved and can no longer be rejected.");
        }

        if (estimate.getStatus() == EstimateStatus.SUPERSEDED) {
            throw new BusinessException(
                    "This estimate has been replaced by a newer revision. Please review the latest estimate.");
        }

        if (estimate.isSupplementary()) {
            recordEvent(estimate.getJobCard(), WorkflowEventAction.SUPPLEMENTARY_ESTIMATE_DECLINED,
                    estimate.getJobCard().getStatus(), estimate.getJobCard().getStatus(),
                    "Customer declined the additional work.", estimate.getId());
        }

        estimate.setStatus(EstimateStatus.REJECTED);

        NotificationEvents.publishJobCardEvent(notificationEventPublisher,
                NotificationEventType.ESTIMATE_REJECTED, estimate.getJobCard(), estimate.getId(),
                System.currentTimeMillis());

        estimate = estimateRepository.save(estimate);

        return estimateMapper.toResponse(estimate);
    }

    @Override
    @Transactional
    public EstimateResponse createEstimate(String jobCardNumber) {

        JobCard jobCard = jobCardRepository
                .findByJobCardNumber(jobCardNumber)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Job Card not found with number : " + jobCardNumber));

        List<Inspection> inspections =
                inspectionRepository.findByComplaintJobCardId(jobCard.getId());

        if (inspections.isEmpty()) {
            throw new BusinessException(
                    "Complete inspection before creating estimate.");
        }

        boolean allCompleted = inspections.stream()
                .allMatch(inspection ->
                        inspection.getStatus() == InspectionStatus.COMPLETED);

        if (!allCompleted) {
            throw new BusinessException(
                    "Complete all complaint inspections before creating estimate.");
        }

        /*
         * Estimate is created as an empty DRAFT.
         *
         * Estimate items are NOT generated automatically from
         * InspectionFinding / InspectionMasterItem.
         *
         * The service advisor adds Labour / Parts
         * complaint-by-complaint.
         */

        requireNoActivePrimaryEstimate(jobCard);

        Long garageId = jobCard.getGarage().getId();

        Optional<Estimate> latestEstimate =
                estimateRepository
                        .findTopByJobCardGarageIdOrderByIdDesc(garageId);

        String estimateNumber =
                EstimateNumberGenerator.generate(
                        jobCard.getGarage().getGarageCode(),
                        latestEstimate
                                .map(Estimate::getEstimateNumber)
                                .orElse(null));

        Estimate estimate = new Estimate();

        estimate.setJobCard(jobCard);
        estimate.setEstimateNumber(estimateNumber);
        estimate.setStatus(EstimateStatus.DRAFT);

        estimate.setSubtotal(BigDecimal.ZERO);
        estimate.setDiscount(BigDecimal.ZERO);
        estimate.setGst(BigDecimal.ZERO);
        estimate.setGrandTotal(BigDecimal.ZERO);

        estimate = estimateRepository.save(estimate);

        return estimateMapper.toResponse(estimate);
    }

    private void createEstimateItems(Estimate estimate) {

        List<InspectionFinding> findings =
                inspectionFindingRepository.findByJobCardIdAndStatusIn(
                        estimate.getJobCard().getId(),
                        List.of(
                                InspectionFindingStatus.FAIL,
                                InspectionFindingStatus.REPAIR_REQUIRED
                        ));

        List<EstimateItem> items = new ArrayList<>();

        BigDecimal subtotal = BigDecimal.ZERO;

        for (InspectionFinding finding : findings) {

            InspectionMasterItem masterItem =
                    finding.getInspectionMasterItem();

            BigDecimal labour =
                    masterItem.getLabourCost() == null
                            ? BigDecimal.ZERO
                            : masterItem.getLabourCost();

            BigDecimal parts =
                    masterItem.getPartCost() == null
                            ? BigDecimal.ZERO
                            : masterItem.getPartCost();

            BigDecimal total = labour.add(parts);

            EstimateItem item = new EstimateItem();

            item.setEstimate(estimate);

            // ✅ Keep complaint traceability
            item.setComplaint(finding.getComplaint());

            // ✅ Keep inspection traceability
            item.setInspectionFinding(finding);

            item.setItemType(EstimateItemType.LABOUR);

            item.setDescription(masterItem.getServiceName());

            item.setQuantity(BigDecimal.ONE);

            item.setUnitPrice(total);

            item.setTotalPrice(total);

            items.add(item);

            subtotal = subtotal.add(total);
        }

        estimateItemRepository.saveAll(items);

        estimate.setSubtotal(subtotal);

        estimate.setDiscount(BigDecimal.ZERO);

        BigDecimal gst = subtotal.multiply(new BigDecimal("0.18"));

        estimate.setGst(gst);

        estimate.setGrandTotal(subtotal.add(gst));

        estimateRepository.save(estimate);
    }

//    private void createEstimateItems(
//            Estimate estimate,
//            List<Inspection> inspections) {
//
//        List<EstimateItem> items = new ArrayList<>();
//
//        for (Inspection inspection : inspections) {
//
//            if (inspection.getRecommendedWork() == null
//                    || inspection.getRecommendedWork().isBlank()) {
//                continue;
//            }
//
//            EstimateItem item = new EstimateItem();
//
//            item.setEstimate(estimate);
//
//            item.setComplaint(inspection.getComplaint());
//
//            item.setItemType(EstimateItemType.LABOUR);
//
//            item.setDescription(
//                    inspection.getRecommendedWork());
//
//            item.setQuantity(BigDecimal.ONE);
//
//            item.setUnitPrice(BigDecimal.ZERO);
//
//            item.setTotalPrice(BigDecimal.ZERO);
//
//            items.add(item);
//        }
//
//        estimateItemRepository.saveAll(items);
//    }

    /**
     * Locked decision: employee estimate approval is MANAGER-only — not
     * OWNER, not SERVICE_ADVISOR (the lock explicitly preserves this
     * distinction even though Owner/Manager are equivalent for other
     * operational JobCard actions), scoped to the manager's own garage.
     * This governs only the employee workflow path (called from both
     * JobCardController and ServiceWorkflowController, which converge on
     * this same method); the customer path (approveEstimate(Long)) uses
     * getOwnedCustomerEstimate exclusively and is untouched by this check.
     */
    private void authorizeEmployeeEstimateApproval(JobCard jobCard) {

        GarageUserPrincipal principal =
                (GarageUserPrincipal) SecurityContextHolder
                        .getContext()
                        .getAuthentication()
                        .getPrincipal();

        // D06: Owner has the Manager's authority here; all other roles are still refused.
        if (!principal.getRoles().contains(RoleCode.MANAGER.name())
                && !principal.getRoles().contains(RoleCode.OWNER.name())) {
            throw new BusinessException(
                    "Only a Manager or the Owner can approve this estimate.");
        }

        if (jobCard.getGarage() == null
                || principal.getGarageId() == null
                || !jobCard.getGarage().getId().equals(principal.getGarageId())) {
            throw new BusinessException(
                    "You are not authorized to approve estimates for this garage.");
        }
    }

    @Override
    @Transactional
    public EstimateResponse approveEstimate(String jobCardNumber) {

        JobCard jobCard = jobCardRepository
                .findByJobCardNumber(jobCardNumber)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Job Card not found : " + jobCardNumber));

        authorizeEmployeeEstimateApproval(jobCard);

        Estimate estimate = estimateRepository
                .findByJobCardIdForUpdate(jobCard.getId())
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Estimate not found for Job Card : "
                                        + jobCardNumber));

        return approveEstimateCanonical(estimate);
    }

    @Override
    @Transactional(readOnly = true)
    public EstimateResponse getEstimateByJobCard(Long jobCardId) {

        return estimateRepository
                .findByJobCardId(jobCardId)
                .map(estimate -> {
                    requireAccessible(estimate);
                    return estimateMapper.toResponse(estimate);
                })
                .orElse(null);
    }

    // ---------------------------------------------------------------------------------------------------------
    // Revisions and supplementary estimates (V97)
    // ---------------------------------------------------------------------------------------------------------

    /**
     * A job card has exactly one primary estimate at a time. A second ORIGINAL would silently fork the agreed price
     * (and broke every single-estimate lookup with a 500), so it is refused; the named alternatives are editing the
     * draft, an estimate revision (before approval) or a supplementary estimate (after approval).
     */
    private void requireNoActivePrimaryEstimate(JobCard jobCard) {

        for (Estimate existing : estimateRepository.findByJobCardIdOrderByIdAsc(jobCard.getId())) {
            if (!existing.isSupplementary() && existing.getStatus() != EstimateStatus.SUPERSEDED) {
                throw new BusinessException(
                        "This job card already has an estimate (" + existing.getEstimateNumber() + "). "
                                + "Edit it, request an estimate revision before approval, or create a supplementary "
                                + "estimate for additional work after approval.",
                        "ESTIMATE_ALREADY_EXISTS");
            }
        }
    }

    /**
     * Customer decision on a supplementary estimate, line by line (the existing selection model): the lines the
     * customer kept become repair work; the lines they removed never do. Approving with nothing kept is a decline.
     * The approved original is never touched.
     */
    private EstimateResponse decideSupplementary(Estimate estimate) {

        if (estimate.getStatus() == EstimateStatus.REJECTED) {
            throw new BusinessException("This additional work was already declined.");
        }

        JobCard jobCard = estimate.getJobCard();
        JobCardStatus from = jobCard.getStatus();

        if (!SUPPLEMENTARY_STAGES.contains(from)) {
            throw new BusinessException(
                    "This additional work can no longer be approved: the job is " + from + ".");
        }

        List<EstimateItem> items = estimateItemRepository.findByEstimateId(estimate.getId());

        boolean anyKept = items.stream().anyMatch(item -> Boolean.TRUE.equals(item.getSelected()));

        if (!anyKept) {
            estimate.setStatus(EstimateStatus.REJECTED);
            recordEvent(jobCard, WorkflowEventAction.SUPPLEMENTARY_ESTIMATE_DECLINED, from, from,
                    "Customer declined every line of the additional work.", estimate.getId());
            NotificationEvents.publishJobCardEvent(notificationEventPublisher,
                    NotificationEventType.ESTIMATE_REJECTED, jobCard, estimate.getId(),
                    System.currentTimeMillis());
            return estimateMapper.toResponse(estimateRepository.save(estimate));
        }

        estimate.setStatus(EstimateStatus.APPROVED);

        // Only the kept lines become work (createRepairTasks skips deselected lines).
        repairTaskService.createRepairTasks(estimate);

        JobCardStatus to = from;

        if (BACK_TO_REPAIR_ON_SUPPLEMENTARY.contains(from)) {
            statusValidator.validateRollback(from, JobCardStatus.REPAIR_PENDING);
            jobCard.setStatus(JobCardStatus.REPAIR_PENDING);
            jobCardRepository.save(jobCard);
            to = JobCardStatus.REPAIR_PENDING;
        }

        recordEvent(jobCard, WorkflowEventAction.SUPPLEMENTARY_ESTIMATE_APPROVED, from, to,
                estimate.getRevisionReason(), estimate.getId());

        NotificationEvents.publishJobCardEvent(notificationEventPublisher,
                NotificationEventType.ESTIMATE_APPROVED, jobCard, estimate.getId(),
                System.currentTimeMillis());

        return estimateMapper.toResponse(estimateRepository.save(estimate));
    }

    @Override
    @Transactional
    public EstimateResponse createSupplementaryEstimate(Long estimateId, CreateSupplementaryEstimateRequest request) {

        requireEstimateEditorRole();

        Estimate anchor = estimateRepository.findById(estimateId)
                .orElseThrow(() -> new ResourceNotFoundException("Estimate not found with id : " + estimateId));

        JobCard jobCard = anchor.getJobCard();

        requireStaffAccess(jobCard, "Estimate not found with id : " + estimateId);

        String reason = request == null || request.getReason() == null ? "" : request.getReason().trim();
        if (reason.isEmpty()) {
            throw new BusinessException("Enter the reason for the additional work.");
        }

        // Always hangs off the job's approved primary estimate (never off another supplementary).
        Estimate parent = estimateRepository.findByJobCardIdForUpdate(jobCard.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Estimate not found with id : " + estimateId));

        if (parent.getStatus() != EstimateStatus.APPROVED) {
            throw new BusinessException(
                    "Additional work can only be added after the estimate is approved. Until then, edit the "
                            + "estimate or request an estimate revision.");
        }

        if (!SUPPLEMENTARY_STAGES.contains(jobCard.getStatus())) {
            throw new BusinessException(
                    "Additional work can only be estimated while the job is in repair or quality check, before "
                            + "it is invoiced (the job is " + jobCard.getStatus() + ").");
        }

        List<Estimate> open = estimateRepository.findByJobCardIdAndEstimateTypeAndStatusInOrderByIdAsc(
                jobCard.getId(), EstimateType.SUPPLEMENTARY, OPEN_STATUSES);

        if (!open.isEmpty()) {
            throw new BusinessException(
                    "Supplementary estimate " + open.get(0).getEstimateNumber() + " is already open for this job. "
                            + "Send it to the customer or delete it before starting another.",
                    "SUPPLEMENTARY_ALREADY_OPEN");
        }

        long previous = estimateRepository.countByJobCardIdAndEstimateType(jobCard.getId(), EstimateType.SUPPLEMENTARY);

        Estimate supplementary = new Estimate();
        supplementary.setJobCard(jobCard);
        supplementary.setEstimateNumber(nextEstimateNumber(jobCard));
        supplementary.setStatus(EstimateStatus.DRAFT);
        supplementary.setEstimateType(EstimateType.SUPPLEMENTARY);
        supplementary.setParentEstimateId(parent.getId());
        supplementary.setRevisionNumber((int) previous + 1);
        supplementary.setRevisionReason(reason);
        supplementary.setRemarks(request.getRemarks());
        supplementary.setGeneratedByUserId(com.garageos.core.security.CurrentActor.userIdOrNull());
        supplementary.setSubtotal(BigDecimal.ZERO);
        supplementary.setDiscount(BigDecimal.ZERO);
        supplementary.setGst(BigDecimal.ZERO);
        supplementary.setGrandTotal(BigDecimal.ZERO);

        supplementary = estimateRepository.save(supplementary);

        recordEvent(jobCard, WorkflowEventAction.SUPPLEMENTARY_ESTIMATE_CREATED, jobCard.getStatus(),
                jobCard.getStatus(), reason, supplementary.getId());

        return estimateMapper.toResponse(supplementary);
    }

    @Override
    @Transactional(readOnly = true)
    public List<EstimateResponse> getEstimateHistory(Long estimateId) {

        Estimate estimate = estimateRepository.findById(estimateId)
                .orElseThrow(() -> new ResourceNotFoundException("Estimate not found with id : " + estimateId));

        requireAccessible(estimate);

        return estimateRepository.findByJobCardIdOrderByIdAsc(estimate.getJobCard().getId())
                .stream()
                .map(estimateMapper::toResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<EstimateResponse> getEstimatesByJobCard(Long jobCardId) {

        JobCard jobCard = jobCardRepository.findById(jobCardId)
                .orElseThrow(() -> new ResourceNotFoundException("Job Card not found with id : " + jobCardId));

        com.garageos.core.security.GarageScope.requireJobCardRead(
                garageScope, jobCard, "Job Card not found with id : " + jobCardId);

        return estimateRepository.findByJobCardIdOrderByIdAsc(jobCardId)
                .stream()
                .map(estimateMapper::toResponse)
                .toList();
    }

    /**
     * Replaces the job's not-yet-approved primary estimate with a new REVISION: every line is copied (the customer
     * decides again, so every copied line starts selected), the old version becomes SUPERSEDED and stays as history.
     * The job card stage is the caller's responsibility (JobRevisionService).
     */
    @Override
    @Transactional
    public EstimateResponse reviseEstimate(JobCard jobCard, String reason) {

        requireEstimateEditorRole();

        Estimate current = estimateRepository.findByJobCardIdForUpdate(jobCard.getId())
                .orElseThrow(() -> new BusinessException("This job card has no estimate to revise yet."));

        if (current.getStatus() == EstimateStatus.APPROVED) {
            throw new BusinessException(
                    "The estimate is already approved and cannot be revised. Create a supplementary estimate for "
                            + "additional work instead.");
        }

        if (current.getStatus() == EstimateStatus.SUPERSEDED) {
            throw new BusinessException("This estimate has already been replaced by a newer revision.");
        }

        Estimate revision = new Estimate();
        revision.setJobCard(jobCard);
        revision.setEstimateNumber(nextEstimateNumber(jobCard));
        revision.setStatus(EstimateStatus.DRAFT);
        revision.setEstimateType(EstimateType.REVISION);
        revision.setParentEstimateId(current.getId());
        revision.setRevisionNumber((current.getRevisionNumber() == null ? 0 : current.getRevisionNumber()) + 1);
        revision.setRevisionReason(reason);
        revision.setRemarks(current.getRemarks());
        revision.setGeneratedByUserId(com.garageos.core.security.CurrentActor.userIdOrNull());
        revision.setSubtotal(current.getSubtotal() == null ? BigDecimal.ZERO : current.getSubtotal());
        revision.setDiscount(current.getDiscount() == null ? BigDecimal.ZERO : current.getDiscount());
        revision.setGst(current.getGst() == null ? BigDecimal.ZERO : current.getGst());
        revision.setGrandTotal(current.getGrandTotal() == null ? BigDecimal.ZERO : current.getGrandTotal());

        revision = estimateRepository.save(revision);

        List<EstimateItem> copies = new ArrayList<>();
        for (EstimateItem line : estimateItemRepository.findByEstimateId(current.getId())) {
            copies.add(copyLine(line, revision));
        }
        estimateItemRepository.saveAll(copies);

        current.setStatus(EstimateStatus.SUPERSEDED);
        estimateRepository.save(current);

        if (totalsCalculator != null && !copies.isEmpty()) {
            totalsCalculator.recalculate(revision);
        }
        // Not sent yet: the garage edits the revision and sends it (PUT /estimates/{id}) like the first version.
        revision.setStatus(EstimateStatus.DRAFT);
        revision = estimateRepository.save(revision);

        return estimateMapper.toResponse(revision);
    }

    private static EstimateItem copyLine(EstimateItem line, Estimate target) {

        EstimateItem copy = new EstimateItem();
        copy.setEstimate(target);
        copy.setComplaint(line.getComplaint());
        copy.setInspectionFinding(line.getInspectionFinding());
        copy.setItemType(line.getItemType());
        copy.setDescription(line.getDescription());
        copy.setQuantity(line.getQuantity());
        copy.setUnitPrice(line.getUnitPrice());
        copy.setTotalPrice(line.getTotalPrice());
        copy.setSelected(Boolean.TRUE);
        copy.setCatalogItemId(line.getCatalogItemId());
        copy.setGarageId(line.getGarageId());
        copy.setUnit(line.getUnit());
        copy.setEntrySource(line.getEntrySource());
        copy.setReviewStatus(line.getReviewStatus());
        copy.setCreatedByUserId(line.getCreatedByUserId());
        copy.setManualNote(line.getManualNote());
        copy.setHsnSacCode(line.getHsnSacCode());
        copy.setTaxRuleCode(line.getTaxRuleCode());
        copy.setGstRatePercent(line.getGstRatePercent());
        return copy;
    }

    private String nextEstimateNumber(JobCard jobCard) {

        Optional<Estimate> latest = estimateRepository
                .findTopByJobCardGarageIdOrderByIdDesc(jobCard.getGarage().getId());

        return EstimateNumberGenerator.generate(
                jobCard.getGarage().getGarageCode(),
                latest.map(Estimate::getEstimateNumber).orElse(null));
    }

    private void recordEvent(JobCard jobCard, WorkflowEventAction action, JobCardStatus from, JobCardStatus to,
                             String reason, Long estimateId) {

        if (workflowEventService != null && jobCard != null) {
            workflowEventService.record(jobCard, action, from, to, reason, "ESTIMATE", estimateId);
        }
    }
}