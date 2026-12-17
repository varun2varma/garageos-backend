package com.garageos.modules.qualitycheck.service.impl;

import com.garageos.core.enums.JobCardStatus;
import com.garageos.core.enums.QualityCheckStatus;
import com.garageos.core.enums.RepairStatus;
import com.garageos.core.exception.BusinessException;
import com.garageos.core.exception.ResourceNotFoundException;
import com.garageos.modules.jobcard.entity.JobCard;
import com.garageos.modules.jobcard.repository.JobCardRepository;
import com.garageos.modules.qualitycheck.dto.request.CreateQualityCheckRequest;
import com.garageos.modules.qualitycheck.dto.response.QualityCheckResponse;
import com.garageos.modules.qualitycheck.entity.QualityCheck;
import com.garageos.modules.qualitycheck.mapper.QualityCheckMapper;
import com.garageos.modules.qualitycheck.repository.QualityCheckRepository;
import com.garageos.modules.qualitycheck.service.QualityCheckService;
import com.garageos.modules.identity.security.principal.GarageUserPrincipal;
import com.garageos.modules.repairtask.entity.RepairTask;
import com.garageos.modules.repairtask.repository.RepairTaskRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import jakarta.transaction.Transactional;
import java.time.LocalDateTime;
import java.util.List;
import com.garageos.modules.qualitycheck.service.QualityInspectorService;
import com.garageos.modules.notification.event.NotificationEventPublisher;
import com.garageos.core.enums.notification.NotificationEventType;
import com.garageos.modules.notification.event.NotificationEvents;
import org.springframework.beans.factory.annotation.Autowired;

@Service
@RequiredArgsConstructor
public class QualityCheckServiceImpl
        implements QualityCheckService {

    /** Inspector eligibility (field-injected so hand-built unit-test instances still work). */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private QualityInspectorService inspectorService;

    /** Membership-based tenant scope (field-injected so hand-built unit-test instances still work). */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.garageos.core.security.GarageScope garageScope;

    @Autowired(required = false)
    private NotificationEventPublisher notificationEventPublisher;

    /** Attempt history (V98). Optional so hand-built unit-test instances still work. */
    @Autowired(required = false)
    private com.garageos.modules.qualitycheck.repository.QualityCheckAttemptRepository attemptRepository;

    @Autowired(required = false)
    private com.garageos.modules.qualitycheck.mapper.QualityCheckAttemptMapper attemptMapper;

    /** Rework that keeps the same technician (V98). Optional so hand-built unit-test instances still work. */
    @Autowired(required = false)
    private com.garageos.modules.repairtask.service.RepairTaskReworkService reworkService;

    @Autowired(required = false)
    private com.garageos.modules.jobcard.service.JobCardWorkflowEventService workflowEventService;

    /** Open supplementary estimates block a QC pass (V97). Optional so hand-built unit-test instances still work. */
    @Autowired(required = false)
    private com.garageos.modules.estimate.repository.EstimateRepository estimateRepository;

    private final QualityCheckRepository repository;

    private final JobCardRepository jobCardRepository;

    private final QualityCheckMapper mapper;

    private final RepairTaskRepository repairTaskRepository;

    @Override
    @Transactional
    public void createQualityCheck(JobCard jobCard) {

        QualityCheck qualityCheck =
                repository.findByJobCardId(jobCard.getId())
                        .orElse(null);

        if (qualityCheck == null) {

            qualityCheck = QualityCheck.builder()
                    .jobCard(jobCard)
                    .status(QualityCheckStatus.PENDING)
                    .build();

        } else {

            qualityCheck.setStatus(QualityCheckStatus.PENDING);
            qualityCheck.setInspectedBy(null);
            qualityCheck.setInspectedAt(null);
            qualityCheck.setRemarks(null);
        }

        repository.save(qualityCheck);
    }

    @Override
    public QualityCheckResponse getQualityCheck(String jobCardNumber) {

        QualityCheck qualityCheck =
                repository.findByJobCardJobCardNumber(jobCardNumber)
                        .orElseThrow(() ->
                                new ResourceNotFoundException(
                                        "Quality Check not found for Job Card : "
                                                + jobCardNumber,
                                        "QUALITY_CHECK_NOT_AVAILABLE"));

        com.garageos.core.security.GarageScope.requireJobCardRead(garageScope, qualityCheck.getJobCard(), "Quality Check not found for Job Card : " + jobCardNumber);

        return withAttemptCount(mapper.toResponse(qualityCheck), qualityCheck.getJobCard().getId());

    }

//    @Override
//    @Transactional
//    public QualityCheckResponse passQualityCheck(
//            String jobCardNumber,
//            CreateQualityCheckRequest request) {
//
//        QualityCheck qualityCheck =
//                repository.findByJobCardJobCardNumber(jobCardNumber)
//                        .orElseThrow(() ->
//                                new ResourceNotFoundException(
//                                        "Quality Check not found."));
//
//        if (qualityCheck.getStatus() == QualityCheckStatus.PASSED) {
//            throw new BusinessException(
//                    "Quality Check already passed.");
//        }
//
//        mapper.updateEntity(request, qualityCheck);
//
//        qualityCheck.setStatus(QualityCheckStatus.PASSED);
//
//        qualityCheck.setInspectedAt(LocalDateTime.now());
//
//        JobCard jobCard = qualityCheck.getJobCard();
//
//        jobCard.setStatus(JobCardStatus.READY_FOR_INVOICE);
//
//        jobCardRepository.save(jobCard);
//
//        qualityCheck = repository.save(qualityCheck);
//
//        return mapper.toResponse(qualityCheck);
//
//    }

    @Override
    @Transactional
    public QualityCheckResponse passQualityCheck(
            String jobCardNumber,
            CreateQualityCheckRequest request) {

        QualityCheck qualityCheck = repository
                .findByJobCardJobCardNumber(jobCardNumber)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Quality Check not found.",
                                "QUALITY_CHECK_NOT_AVAILABLE"));

        JobCard jobCard = qualityCheck.getJobCard();

        authorizeQualityCheckAction(jobCard);

        if (jobCard.getStatus() != JobCardStatus.QUALITY_CHECK) {
            throw new BusinessException(
                    "Quality Check is not currently active for this Job Card.");
        }

        requireNoOpenSupplementary(jobCard);

        mapper.updateEntity(request, qualityCheck);
        applyInspector(qualityCheck, request, jobCard);

        qualityCheck.setStatus(QualityCheckStatus.PASSED);
        qualityCheck.setInspectedAt(LocalDateTime.now());

        jobCard.setStatus(JobCardStatus.READY_FOR_INVOICE);

        NotificationEvents.publishJobCardEvent(notificationEventPublisher,
                NotificationEventType.QUALITY_CHECK_PASSED, jobCard, System.currentTimeMillis());

        repository.save(qualityCheck);
        jobCardRepository.save(jobCard);

        Long attemptId = recordAttempt(qualityCheck, jobCard);
        recordEvent(jobCard, com.garageos.core.enums.WorkflowEventAction.QC_PASSED,
                JobCardStatus.QUALITY_CHECK, JobCardStatus.READY_FOR_INVOICE, qualityCheck.getRemarks(), attemptId);

        return withAttemptCount(mapper.toResponse(qualityCheck), jobCard.getId());
    }

    @Override
    @Transactional
    public QualityCheckResponse failQualityCheck(
            String jobCardNumber,
            CreateQualityCheckRequest request) {

        QualityCheck qualityCheck = repository
                .findByJobCardJobCardNumber(jobCardNumber)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Quality Check not found.",
                                "QUALITY_CHECK_NOT_AVAILABLE"));

        JobCard jobCard = qualityCheck.getJobCard();

        authorizeQualityCheckAction(jobCard);

        if (jobCard.getStatus() != JobCardStatus.QUALITY_CHECK) {
            throw new BusinessException(
                    "Quality Check is not currently active for this Job Card.");
        }

        mapper.updateEntity(request, qualityCheck);
        applyInspector(qualityCheck, request, jobCard);

        qualityCheck.setStatus(QualityCheckStatus.FAILED);
        qualityCheck.setInspectedAt(LocalDateTime.now());

        jobCard.setStatus(JobCardStatus.REPAIR_PENDING);

        java.util.List<Long> reworkTechnicianUserIds;

        if (reworkService != null) {
            // V98: the failed attempt stays in history, CANCELLED tasks stay cancelled, and each reworked task keeps
            // its technician (a fresh assignment the same mechanic can accept) instead of being stripped.
            com.garageos.modules.repairtask.service.RepairTaskReworkService.ReworkResult rework =
                    reworkService.reopenForRework(jobCard, request.getReworkRepairTaskIds(), request.getRemarks());
            reworkTechnicianUserIds = rework.technicianUserIds();
        } else {
            // Hand-built unit-test instances only (the running application always has the rework service).
            List<RepairTask> repairTasks =
                    repairTaskRepository.findByJobCardIdOrderById(jobCard.getId());

            reworkTechnicianUserIds = repairTasks.stream()
                    .filter(t -> t.getStatus() != RepairStatus.CANCELLED)
                    .map(RepairTask::getJobAssignment)
                    .filter(java.util.Objects::nonNull)
                    .filter(a -> a.getStatus() != com.garageos.core.enums.JobAssignmentStatus.CANCELLED)
                    .map(a -> a.getUser().getId())
                    .distinct()
                    .toList();

            for (RepairTask task : repairTasks) {
                if (task.getStatus() == RepairStatus.CANCELLED) {
                    continue;
                }
                task.setStatus(RepairStatus.PENDING);
                task.setJobAssignment(null);
                task.setAssignedAt(null);
                task.setStartedAt(null);
                task.setCompletedAt(null);
            }

            repairTaskRepository.saveAll(repairTasks);
        }

        if (notificationEventPublisher != null) {
            notificationEventPublisher.publish(
                    NotificationEvents.jobCardEvent(NotificationEventType.QUALITY_CHECK_FAILED,
                                    jobCard, jobCard.getId(), System.currentTimeMillis())
                            .technicianUserIds(reworkTechnicianUserIds));
        }

        repository.save(qualityCheck);
        jobCardRepository.save(jobCard);

        Long attemptId = recordAttempt(qualityCheck, jobCard);
        recordEvent(jobCard, com.garageos.core.enums.WorkflowEventAction.QC_FAILED,
                JobCardStatus.QUALITY_CHECK, JobCardStatus.REPAIR_PENDING, qualityCheck.getRemarks(), attemptId);
        recordEvent(jobCard, com.garageos.core.enums.WorkflowEventAction.REWORK_ASSIGNED,
                JobCardStatus.REPAIR_PENDING, JobCardStatus.REPAIR_PENDING, qualityCheck.getRemarks(), attemptId);

        return withAttemptCount(mapper.toResponse(qualityCheck), jobCard.getId());
    }

    /**
     * D10: the inspector is a validated employee of the job card garage, recorded by stable user id with a name
     * snapshot taken from that employee. Free text from the request is never trusted.
     */
    private void applyInspector(QualityCheck qualityCheck, CreateQualityCheckRequest request, JobCard jobCard) {

        if (inspectorService == null) {
            // hand-built unit-test instances only; the running application always has the service
            qualityCheck.setInspectedBy(request.getInspectedBy());
            return;
        }

        com.garageos.modules.identity.entity.User inspector =
                inspectorService.requireEligible(request.getInspectedByUserId(), jobCard.getGarage().getId());

        qualityCheck.setInspectedByUserId(inspector.getId());
        qualityCheck.setInspectedBy(QualityInspectorService.displayName(inspector));
    }

    /**
     * Corrective fix for Defect #6: passQualityCheck()/failQualityCheck()
     * relied solely on @PreAuthorize(JOBCARD_OPERATIONAL_ROLES) at the
     * controller (role-only, no tenant scoping), so a MANAGER/OWNER/
     * SERVICE_ADVISOR from any garage could pass or fail QC on any other
     * garage's JobCard. Mirrors the garage-match check already used
     * successfully in RepairTaskServiceImpl.authorizeRepairTaskAction().
     */
    private void authorizeQualityCheckAction(JobCard jobCard) {

        GarageUserPrincipal principal =
                (GarageUserPrincipal) SecurityContextHolder
                        .getContext()
                        .getAuthentication()
                        .getPrincipal();

        if (jobCard.getGarage() == null
                || !com.garageos.core.security.GarageScope.isMemberOfGarage(
                        garageScope, principal, jobCard.getGarage().getId())) {

            throw new BusinessException(
                    "E4: This Job Card does not belong to your garage.");
        }
    }

//    @Override
//    @Transactional
//    public QualityCheckResponse failQualityCheck(
//            Long jobCardId,
//            CreateQualityCheckRequest request) {
//
//        QualityCheck qualityCheck =
//                repository.findByJobCardId(jobCardId)
//                        .orElseThrow(() ->
//                                new ResourceNotFoundException(
//                                        "Quality Check not found."));
//
//        mapper.updateEntity(request, qualityCheck);
//
//        qualityCheck.setStatus(QualityCheckStatus.FAILED);
//
//        qualityCheck.setInspectedAt(LocalDateTime.now());
//
//        JobCard jobCard = qualityCheck.getJobCard();
//
//        jobCard.setStatus(JobCardStatus.REPAIR_PENDING);
//
//        jobCardRepository.save(jobCard);
//
//        qualityCheck = repository.save(qualityCheck);
//
//        return mapper.toResponse(qualityCheck);
//
//    }


    @Override
    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    public List<com.garageos.modules.qualitycheck.dto.response.QualityCheckAttemptResponse> getAttempts(
            String jobCardNumber) {

        JobCard jobCard = jobCardRepository.findByJobCardNumber(jobCardNumber)
                .orElseThrow(() -> new ResourceNotFoundException("Job Card not found : " + jobCardNumber));

        com.garageos.core.security.GarageScope.requireJobCardRead(
                garageScope, jobCard, "Job Card not found : " + jobCardNumber);

        if (attemptRepository == null || attemptMapper == null) {
            return List.of();
        }

        return attemptMapper.toResponse(attemptRepository.findByJobCardIdOrderByAttemptNumberAsc(jobCard.getId()));
    }

    /**
     * V97: while additional work awaits the customer's decision the job cannot pass QC (the vehicle would move on
     * to invoicing without that decision). Repair work on the approved lines continues meanwhile.
     */
    private void requireNoOpenSupplementary(JobCard jobCard) {

        if (estimateRepository == null) {
            return;
        }

        boolean pending = estimateRepository.existsByJobCardIdAndEstimateTypeAndStatusIn(
                jobCard.getId(),
                com.garageos.core.enums.EstimateType.SUPPLEMENTARY,
                java.util.EnumSet.of(
                        com.garageos.core.enums.EstimateStatus.DRAFT,
                        com.garageos.core.enums.EstimateStatus.SENT_FOR_APPROVAL,
                        com.garageos.core.enums.EstimateStatus.WAITING_FOR_APPROVAL));

        if (pending) {
            throw new BusinessException(
                    "Quality check cannot pass while a supplementary estimate is awaiting the customer's decision. "
                            + "Repair work on the approved items can continue.",
                    "SUPPLEMENTARY_ESTIMATE_PENDING");
        }
    }

    /** Appends the decided attempt to the immutable history (V98); returns its id. */
    private Long recordAttempt(QualityCheck qualityCheck, JobCard jobCard) {

        if (attemptRepository == null) {
            return null;
        }

        com.garageos.modules.qualitycheck.entity.QualityCheckAttempt attempt =
                new com.garageos.modules.qualitycheck.entity.QualityCheckAttempt();
        attempt.setJobCardId(jobCard.getId());
        attempt.setQualityCheckId(qualityCheck.getId());
        attempt.setAttemptNumber((int) attemptRepository.countByJobCardId(jobCard.getId()) + 1);
        attempt.setResult(qualityCheck.getStatus());
        attempt.setInspectedBy(qualityCheck.getInspectedBy());
        attempt.setInspectedByUserId(qualityCheck.getInspectedByUserId());
        attempt.setRemarks(qualityCheck.getRemarks());
        attempt.setInspectedAt(qualityCheck.getInspectedAt() != null ? qualityCheck.getInspectedAt() : LocalDateTime.now());

        attempt = attemptRepository.save(attempt);

        return attempt == null ? null : attempt.getId();
    }

    private void recordEvent(JobCard jobCard, com.garageos.core.enums.WorkflowEventAction action,
                             JobCardStatus from, JobCardStatus to, String reason, Long attemptId) {

        if (workflowEventService != null) {
            workflowEventService.record(jobCard, action, from, to, reason, "QUALITY_CHECK_ATTEMPT", attemptId);
        }
    }

    private QualityCheckResponse withAttemptCount(QualityCheckResponse response, Long jobCardId) {

        if (response != null) {
            response.setAttemptCount(attemptRepository == null ? 0 : (int) attemptRepository.countByJobCardId(jobCardId));
        }
        return response;
    }
}