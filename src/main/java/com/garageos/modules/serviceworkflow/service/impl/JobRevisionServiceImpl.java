package com.garageos.modules.serviceworkflow.service.impl;

import com.garageos.core.enums.ComplaintStatus;
import com.garageos.core.enums.EstimateStatus;
import com.garageos.core.enums.InspectionStatus;
import com.garageos.core.enums.JobCardStatus;
import com.garageos.core.enums.WorkflowEventAction;
import com.garageos.core.enums.identity.RoleCode;
import com.garageos.core.enums.notification.NotificationEventType;
import com.garageos.core.exception.BusinessException;
import com.garageos.core.exception.ResourceNotFoundException;
import com.garageos.core.security.GarageScope;
import com.garageos.modules.complaint.entity.Complaint;
import com.garageos.modules.complaint.repository.ComplaintRepository;
import com.garageos.modules.estimate.dto.response.EstimateResponse;
import com.garageos.modules.estimate.repository.EstimateRepository;
import com.garageos.modules.estimate.service.EstimateService;
import com.garageos.modules.identity.security.principal.GarageUserPrincipal;
import com.garageos.modules.inspection.entity.Inspection;
import com.garageos.modules.inspection.repository.InspectionRepository;
import com.garageos.modules.jobcard.dto.response.JobCardWorkflowEventResponse;
import com.garageos.modules.jobcard.entity.JobCard;
import com.garageos.modules.jobcard.entity.JobCardWorkflowEvent;
import com.garageos.modules.jobcard.mapper.JobCardWorkflowEventMapper;
import com.garageos.modules.jobcard.repository.JobCardRepository;
import com.garageos.modules.jobcard.service.JobCardWorkflowEventService;
import com.garageos.modules.jobcard.validator.JobCardStatusValidator;
import com.garageos.modules.notification.event.NotificationEventPublisher;
import com.garageos.modules.notification.event.NotificationEvents;
import com.garageos.modules.repairtask.service.RepairTaskReworkService;
import com.garageos.modules.serviceworkflow.dto.request.RecordFindingRequest;
import com.garageos.modules.serviceworkflow.dto.request.RevisionActionRequest;
import com.garageos.modules.serviceworkflow.dto.response.RecordFindingResponse;
import com.garageos.modules.serviceworkflow.dto.response.RevisionActionResponse;
import com.garageos.modules.serviceworkflow.service.JobRevisionService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class JobRevisionServiceImpl implements JobRevisionService {

    /** Stages after which the inspection is done and before which the job is invoiced. */
    static final Set<JobCardStatus> PRE_APPROVAL_REINSPECTION = EnumSet.of(
            JobCardStatus.INSPECTION_COMPLETED,
            JobCardStatus.ESTIMATE_PENDING,
            JobCardStatus.WAITING_FOR_APPROVAL);

    /** Approved and not yet invoiced: re-inspection is recorded, new work goes through a supplementary estimate. */
    static final Set<JobCardStatus> POST_APPROVAL_REINSPECTION = EnumSet.of(
            JobCardStatus.REPAIR_PENDING,
            JobCardStatus.REPAIR_IN_PROGRESS,
            JobCardStatus.REPAIR_COMPLETED,
            JobCardStatus.QUALITY_CHECK,
            JobCardStatus.READY_FOR_INVOICE);

    static final Set<JobCardStatus> RETURN_TO_REPAIR_FROM = EnumSet.of(
            JobCardStatus.QUALITY_CHECK,
            JobCardStatus.READY_FOR_INVOICE);

    /** Stages in which a new finding / complaint may be recorded (inspection started, job not yet invoiced). */
    static final Set<JobCardStatus> FINDING_STAGES = EnumSet.of(
            JobCardStatus.INSPECTION_PENDING,
            JobCardStatus.INSPECTION_COMPLETED,
            JobCardStatus.ESTIMATE_PENDING,
            JobCardStatus.WAITING_FOR_APPROVAL,
            JobCardStatus.REPAIR_PENDING,
            JobCardStatus.REPAIR_IN_PROGRESS,
            JobCardStatus.REPAIR_COMPLETED,
            JobCardStatus.QUALITY_CHECK,
            JobCardStatus.READY_FOR_INVOICE);

    @Autowired(required = false)
    private NotificationEventPublisher notificationEventPublisher;

    /** Resolves event actor names for the history. Optional so constructor-built tests are unaffected. */
    @Autowired(required = false)
    private com.garageos.modules.identity.repository.UserRepository userRepository;

    private final JobCardRepository jobCardRepository;
    private final ComplaintRepository complaintRepository;
    private final InspectionRepository inspectionRepository;
    private final EstimateRepository estimateRepository;
    private final EstimateService estimateService;
    private final RepairTaskReworkService reworkService;
    private final JobCardWorkflowEventService eventService;
    private final JobCardWorkflowEventMapper eventMapper;
    private final JobCardStatusValidator statusValidator;
    private final GarageScope garageScope;

    @Override
    @Transactional
    public RecordFindingResponse recordFinding(Long jobCardId, RecordFindingRequest request) {

        JobCard jobCard = jobCardRepository.findById(jobCardId)
                .orElseThrow(() -> new ResourceNotFoundException("Job Card not found with id : " + jobCardId));

        GarageScope.requireJobCardStaff(garageScope, jobCard, "Job Card not found with id : " + jobCardId);
        requireRevisionRole();

        String text = request == null || request.getComplaint() == null ? "" : request.getComplaint().trim();
        if (text.isEmpty()) {
            throw new BusinessException("Describe the finding.");
        }

        JobCardStatus status = jobCard.getStatus();

        if (!FINDING_STAGES.contains(status)) {
            throw new BusinessException(
                    "A new finding can only be recorded after the inspection has started and before the job is "
                            + "invoiced (the job is " + status + ").");
        }

        Complaint complaint = new Complaint();
        complaint.setJobCard(jobCard);
        complaint.setComplaint(text);
        complaint.setStatus(ComplaintStatus.OPEN);
        complaint = complaintRepository.save(complaint);

        // The finding is inspected as it is raised, so it never leaves the inspection stage incomplete (the
        // "inspection count must match complaint count" rule keeps holding).
        Inspection inspection = new Inspection();
        inspection.setComplaint(complaint);
        inspection.setInspectionNotes(blankToNull(request.getInspectionNotes()));
        inspection.setRecommendedWork(blankToNull(request.getRecommendedWork()));
        inspection.setStatus(InspectionStatus.COMPLETED);
        inspection = inspectionRepository.save(inspection);

        JobCardWorkflowEvent event = eventService.record(jobCard, WorkflowEventAction.ADDITIONAL_FINDING_RECORDED,
                status, status, text, "COMPLAINT", complaint.getId());

        return RecordFindingResponse.builder()
                .jobCardId(jobCard.getId())
                .jobCardStatus(status.name())
                .complaintId(complaint.getId())
                .complaint(complaint.getComplaint())
                .inspectionId(inspection == null ? null : inspection.getId())
                .eventId(event == null ? null : event.getId())
                .build();
    }

    @Override
    @Transactional
    public RevisionActionResponse requestReinspection(String jobCardNumber, RevisionActionRequest request) {

        JobCard jobCard = staffJobCard(jobCardNumber);
        requireRevisionRole();
        String reason = requireReason(request);

        JobCardStatus from = jobCard.getStatus();
        JobCardStatus to;

        if (PRE_APPROVAL_REINSPECTION.contains(from)) {

            statusValidator.validateRollback(from, JobCardStatus.INSPECTION_PENDING);

            // Inspections are reopened, never deleted: their notes stay as the starting point.
            List<Inspection> inspections = inspectionRepository.findByComplaintJobCardId(jobCard.getId());
            for (Inspection inspection : inspections) {
                inspection.setStatus(InspectionStatus.PENDING);
            }
            inspectionRepository.saveAll(inspections);

            // An estimate already with the customer is pulled back: it no longer reflects the inspection.
            estimateRepository.findByJobCardId(jobCard.getId())
                    .filter(e -> e.getStatus() == EstimateStatus.WAITING_FOR_APPROVAL
                            || e.getStatus() == EstimateStatus.SENT_FOR_APPROVAL)
                    .ifPresent(e -> {
                        e.setStatus(EstimateStatus.DRAFT);
                        estimateRepository.save(e);
                    });

            to = JobCardStatus.INSPECTION_PENDING;
            jobCard.setStatus(to);
            jobCardRepository.save(jobCard);

        } else if (POST_APPROVAL_REINSPECTION.contains(from)) {
            // The approved estimate is final: the job keeps its stage and any new work found is recorded as a
            // finding and priced on a supplementary estimate.
            to = from;
        } else {
            throw new BusinessException(
                    "A re-inspection can only be requested after the inspection is completed and before the job is "
                            + "invoiced (the job is " + from + ").");
        }

        JobCardWorkflowEvent event = eventService.record(
                jobCard, WorkflowEventAction.REINSPECTION_REQUESTED, from, to, reason, null, null);

        return response(jobCard, WorkflowEventAction.REINSPECTION_REQUESTED, from, to, reason, event)
                .build();
    }

    @Override
    @Transactional
    public RevisionActionResponse returnToRepair(String jobCardNumber, RevisionActionRequest request) {

        JobCard jobCard = staffJobCard(jobCardNumber);
        requireRevisionRole();
        String reason = requireReason(request);

        JobCardStatus from = jobCard.getStatus();

        if (!RETURN_TO_REPAIR_FROM.contains(from)) {
            throw new BusinessException(
                    "A job can only be returned to repair from quality check or ready-for-invoice (the job is "
                            + from + ").");
        }

        statusValidator.validateRollback(from, JobCardStatus.REPAIR_PENDING);

        RepairTaskReworkService.ReworkResult rework =
                reworkService.reopenForRework(jobCard, request.getRepairTaskIds(), reason);

        if (rework.reopenedTaskIds().isEmpty()) {
            throw new BusinessException("There are no repair tasks to rework on this job card.");
        }

        jobCard.setStatus(JobCardStatus.REPAIR_PENDING);
        jobCardRepository.save(jobCard);

        if (notificationEventPublisher != null) {
            for (RepairTaskReworkService.ReworkAssignment a : rework.assignments()) {
                notificationEventPublisher.publish(
                        NotificationEvents.jobCardEvent(NotificationEventType.REPAIR_TASK_ASSIGNED,
                                        jobCard, a.repairTaskId(), a.assignmentId())
                                .technicianUserIds(List.of(a.technicianUserId())));
            }
        }

        JobCardWorkflowEvent event = eventService.record(jobCard, WorkflowEventAction.RETURNED_TO_REPAIR, from,
                JobCardStatus.REPAIR_PENDING, reason, null, null);
        eventService.record(jobCard, WorkflowEventAction.REWORK_ASSIGNED, JobCardStatus.REPAIR_PENDING,
                JobCardStatus.REPAIR_PENDING, reason, null, null);

        return response(jobCard, WorkflowEventAction.RETURNED_TO_REPAIR, from, JobCardStatus.REPAIR_PENDING,
                reason, event)
                .reopenedRepairTaskIds(rework.reopenedTaskIds())
                .build();
    }

    @Override
    @Transactional
    public RevisionActionResponse requestEstimateRevision(String jobCardNumber, RevisionActionRequest request) {

        JobCard jobCard = staffJobCard(jobCardNumber);
        requireRevisionRole();
        String reason = requireReason(request);

        JobCardStatus from = jobCard.getStatus();

        if (from != JobCardStatus.WAITING_FOR_APPROVAL) {
            throw new BusinessException(
                    "An estimate revision can only be requested while the estimate is waiting for the customer's "
                            + "approval (the job is " + from + "). Before that, edit the estimate; after approval, "
                            + "create a supplementary estimate.");
        }

        statusValidator.validateRollback(from, JobCardStatus.ESTIMATE_PENDING);

        EstimateResponse revision = estimateService.reviseEstimate(jobCard, reason);

        jobCard.setStatus(JobCardStatus.ESTIMATE_PENDING);
        jobCardRepository.save(jobCard);

        JobCardWorkflowEvent event = eventService.record(jobCard, WorkflowEventAction.ESTIMATE_REVISION_REQUESTED,
                from, JobCardStatus.ESTIMATE_PENDING, reason, "ESTIMATE", revision == null ? null : revision.getId());

        return response(jobCard, WorkflowEventAction.ESTIMATE_REVISION_REQUESTED, from,
                JobCardStatus.ESTIMATE_PENDING, reason, event)
                .estimate(revision)
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public List<JobCardWorkflowEventResponse> getEvents(String jobCardNumber) {

        JobCard jobCard = staffJobCard(jobCardNumber);

        List<JobCardWorkflowEventResponse> events = eventMapper.toResponse(eventService.history(jobCard.getId()));

        withActorNames(events);

        return events;
    }

    /** Fills actorName from actorUserId in one lookup; unknown users (or no repository) leave it null. */
    private void withActorNames(List<JobCardWorkflowEventResponse> events) {

        if (userRepository == null || events == null || events.isEmpty()) {
            return;
        }

        java.util.Set<Long> ids = events.stream()
                .map(JobCardWorkflowEventResponse::getActorUserId)
                .filter(java.util.Objects::nonNull)
                .collect(java.util.stream.Collectors.toSet());

        if (ids.isEmpty()) {
            return;
        }

        java.util.Map<Long, String> names = new java.util.HashMap<>();
        for (com.garageos.modules.identity.entity.User user : userRepository.findAllById(ids)) {
            String first = user.getFirstName() == null ? "" : user.getFirstName().trim();
            String last = user.getLastName() == null ? "" : user.getLastName().trim();
            String full = (first + " " + last).trim();
            if (!full.isEmpty()) {
                names.put(user.getId(), full);
            }
        }

        for (JobCardWorkflowEventResponse event : events) {
            if (event.getActorUserId() != null) {
                event.setActorName(names.get(event.getActorUserId()));
            }
        }
    }

    // ---------------------------------------------------------------------------------------------------------

    private JobCard staffJobCard(String jobCardNumber) {

        JobCard jobCard = jobCardRepository.findByJobCardNumber(jobCardNumber)
                .orElseThrow(() -> new ResourceNotFoundException("Job Card not found : " + jobCardNumber));

        GarageScope.requireJobCardStaff(garageScope, jobCard, "Job Card not found : " + jobCardNumber);

        return jobCard;
    }

    /**
     * Manager and Owner; the Service Advisor too, because these actions only move the job within stages the advisor
     * already drives (inspection, estimate, quality check, invoice). Everyone else is refused.
     */
    private void requireRevisionRole() {

        GarageUserPrincipal principal = garageScope.principal();

        boolean allowed = garageScope.hasRole(principal, RoleCode.MANAGER)
                || garageScope.hasRole(principal, RoleCode.OWNER)
                || garageScope.hasRole(principal, RoleCode.SERVICE_ADVISOR);

        if (!allowed) {
            throw new org.springframework.security.access.AccessDeniedException(
                    "Only a Manager, Service Advisor or the Owner can do this.");
        }
    }

    private static String requireReason(RevisionActionRequest request) {

        String reason = request == null || request.getReason() == null ? "" : request.getReason().trim();

        if (reason.isEmpty()) {
            throw new BusinessException("A reason is required.");
        }

        return reason;
    }

    private static RevisionActionResponse.RevisionActionResponseBuilder response(
            JobCard jobCard, WorkflowEventAction action, JobCardStatus from, JobCardStatus to, String reason,
            JobCardWorkflowEvent event) {

        return RevisionActionResponse.builder()
                .jobCardNumber(jobCard.getJobCardNumber())
                .action(action.name())
                .fromStatus(from == null ? null : from.name())
                .toStatus(to == null ? null : to.name())
                .reason(reason)
                .eventId(event == null ? null : event.getId())
                .occurredAt(event == null ? null : event.getCreatedAt());
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
