package com.garageos.modules.serviceworkflow.service;

import com.garageos.core.enums.*;
import com.garageos.core.exception.BusinessException;
import com.garageos.core.security.GarageScope;
import com.garageos.modules.complaint.entity.Complaint;
import com.garageos.modules.complaint.repository.ComplaintRepository;
import com.garageos.modules.estimate.dto.response.EstimateResponse;
import com.garageos.modules.estimate.entity.Estimate;
import com.garageos.modules.estimate.repository.EstimateRepository;
import com.garageos.modules.estimate.service.EstimateService;
import com.garageos.modules.inspection.entity.Inspection;
import com.garageos.modules.inspection.repository.InspectionRepository;
import com.garageos.modules.jobcard.entity.JobCard;
import com.garageos.modules.jobcard.entity.JobCardWorkflowEvent;
import com.garageos.modules.jobcard.mapper.JobCardWorkflowEventMapperImpl;
import com.garageos.modules.jobcard.repository.JobCardRepository;
import com.garageos.modules.jobcard.service.JobCardWorkflowEventService;
import com.garageos.modules.jobcard.validator.JobCardStatusValidator;
import com.garageos.modules.repairtask.service.RepairTaskReworkService;
import com.garageos.modules.serviceworkflow.dto.request.RecordFindingRequest;
import com.garageos.modules.serviceworkflow.dto.request.RevisionActionRequest;
import com.garageos.modules.serviceworkflow.dto.response.RevisionActionResponse;
import com.garageos.modules.serviceworkflow.service.impl.JobRevisionServiceImpl;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;

import static com.garageos.support.RevisionTestData.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Named, reasoned, audited "go back" actions (V97). */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class JobRevisionServiceTest {

    @Mock private JobCardRepository jobCardRepository;
    @Mock private ComplaintRepository complaintRepository;
    @Mock private InspectionRepository inspectionRepository;
    @Mock private EstimateRepository estimateRepository;
    @Mock private EstimateService estimateService;
    @Mock private RepairTaskReworkService reworkService;
    @Mock private JobCardWorkflowEventService events;
    @Mock private GarageScope garageScope;

    private JobRevisionServiceImpl service;
    private JobCard job;

    @BeforeEach
    void setUp() {
        service = new JobRevisionServiceImpl(jobCardRepository, complaintRepository, inspectionRepository,
                estimateRepository, estimateService, reworkService, events, new JobCardWorkflowEventMapperImpl(),
                new JobCardStatusValidator(), garageScope);
        job = jobCard(JobCardStatus.QUALITY_CHECK);
        when(jobCardRepository.findByJobCardNumber(job.getJobCardNumber())).thenReturn(Optional.of(job));
        when(jobCardRepository.findById(10L)).thenReturn(Optional.of(job));
        when(garageScope.allowedGarageIds(any())).thenReturn(java.util.Set.of(GARAGE_ID));
        when(garageScope.principal()).thenAnswer(inv -> GarageScope.currentOrNull());
        when(garageScope.hasRole(any(), any())).thenAnswer(inv -> {
            var p = (com.garageos.modules.identity.security.principal.GarageUserPrincipal) inv.getArgument(0);
            return p.getRoles().contains(((Enum<?>) inv.getArgument(1)).name());
        });
        when(events.record(any(), any(), any(), any(), any(), any(), any())).thenAnswer(inv -> {
            JobCardWorkflowEvent e = new JobCardWorkflowEvent();
            ReflectionTestUtils.setField(e, "id", 77L);
            e.setAction(inv.getArgument(1));
            return e;
        });
        actAs(7, "MANAGER");
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private static RevisionActionRequest reason(String reason, Long... taskIds) {
        RevisionActionRequest r = new RevisionActionRequest();
        r.setReason(reason);
        r.setRepairTaskIds(taskIds.length == 0 ? null : List.of(taskIds));
        return r;
    }

    @Test
    void returnToRepairFromQcReopensTasksRecordsAnImmutableEventAndReturnsTheNewState() {
        when(reworkService.reopenForRework(job, List.of(1L), "Paint run on bumper"))
                .thenReturn(new RepairTaskReworkService.ReworkResult(List.of(1L), List.of(31L),
                        List.of(new RepairTaskReworkService.ReworkAssignment(1L, 500L, 31L))));

        RevisionActionResponse result = service.returnToRepair(job.getJobCardNumber(), reason("Paint run on bumper", 1L));

        assertThat(job.getStatus()).isEqualTo(JobCardStatus.REPAIR_PENDING);
        assertThat(result.getFromStatus()).isEqualTo("QUALITY_CHECK");
        assertThat(result.getToStatus()).isEqualTo("REPAIR_PENDING");
        assertThat(result.getEventId()).isEqualTo(77L);
        assertThat(result.getReopenedRepairTaskIds()).containsExactly(1L);
        verify(events).record(job, WorkflowEventAction.RETURNED_TO_REPAIR, JobCardStatus.QUALITY_CHECK,
                JobCardStatus.REPAIR_PENDING, "Paint run on bumper", null, null);
    }

    @Test
    void returnToRepairIsRefusedOutsideQcAndReadyForInvoiceAndWithoutAReason() {
        job.setStatus(JobCardStatus.INVOICE_GENERATED);
        assertThatThrownBy(() -> service.returnToRepair(job.getJobCardNumber(), reason("x")))
                .isInstanceOf(BusinessException.class).hasMessageContaining("quality check or ready-for-invoice");

        job.setStatus(JobCardStatus.READY_FOR_INVOICE);
        assertThatThrownBy(() -> service.returnToRepair(job.getJobCardNumber(), reason("  ")))
                .isInstanceOf(BusinessException.class).hasMessageContaining("reason");

        verify(events, never()).record(any(), any(), any(), any(), any(), any(), any());
        assertThat(job.getStatus()).isEqualTo(JobCardStatus.READY_FOR_INVOICE);
    }

    @Test
    void technicianCannotRollAJobBack() {
        actAs(9, "TECHNICIAN");
        assertThatThrownBy(() -> service.returnToRepair(job.getJobCardNumber(), reason("x")))
                .isInstanceOf(AccessDeniedException.class);
        assertThat(job.getStatus()).isEqualTo(JobCardStatus.QUALITY_CHECK);
    }

    @Test
    void reinspectionBeforeApprovalReopensInspectionsAndPullsTheEstimateBackFromTheCustomer() {
        job.setStatus(JobCardStatus.WAITING_FOR_APPROVAL);
        Inspection inspection = new Inspection();
        inspection.setStatus(InspectionStatus.COMPLETED);
        inspection.setInspectionNotes("pads worn");
        when(inspectionRepository.findByComplaintJobCardId(10L)).thenReturn(List.of(inspection));
        Estimate sent = estimate(1, job, EstimateType.ORIGINAL, EstimateStatus.WAITING_FOR_APPROVAL);
        when(estimateRepository.findByJobCardId(10L)).thenReturn(Optional.of(sent));

        RevisionActionResponse result = service.requestReinspection(job.getJobCardNumber(), reason("Customer reports noise"));

        assertThat(job.getStatus()).isEqualTo(JobCardStatus.INSPECTION_PENDING);
        assertThat(inspection.getStatus()).isEqualTo(InspectionStatus.PENDING);
        assertThat(inspection.getInspectionNotes()).isEqualTo("pads worn");
        assertThat(sent.getStatus()).isEqualTo(EstimateStatus.DRAFT);
        assertThat(result.getToStatus()).isEqualTo("INSPECTION_PENDING");
        verify(events).record(job, WorkflowEventAction.REINSPECTION_REQUESTED, JobCardStatus.WAITING_FOR_APPROVAL,
                JobCardStatus.INSPECTION_PENDING, "Customer reports noise", null, null);
    }

    @Test
    void reinspectionAfterApprovalKeepsTheStageAndIsStillRecorded() {
        job.setStatus(JobCardStatus.REPAIR_IN_PROGRESS);

        RevisionActionResponse result = service.requestReinspection(job.getJobCardNumber(), reason("Check wipers"));

        assertThat(job.getStatus()).isEqualTo(JobCardStatus.REPAIR_IN_PROGRESS);
        assertThat(result.getToStatus()).isEqualTo("REPAIR_IN_PROGRESS");
        verify(events).record(job, WorkflowEventAction.REINSPECTION_REQUESTED, JobCardStatus.REPAIR_IN_PROGRESS,
                JobCardStatus.REPAIR_IN_PROGRESS, "Check wipers", null, null);
    }

    @Test
    void reinspectionIsRefusedOnceInvoiced() {
        job.setStatus(JobCardStatus.INVOICE_GENERATED);
        assertThatThrownBy(() -> service.requestReinspection(job.getJobCardNumber(), reason("x")))
                .isInstanceOf(BusinessException.class).hasMessageContaining("before the job is invoiced");
    }

    @Test
    void estimateRevisionOnlyWhileWaitingForApproval() {
        job.setStatus(JobCardStatus.REPAIR_PENDING);
        assertThatThrownBy(() -> service.requestEstimateRevision(job.getJobCardNumber(), reason("x")))
                .isInstanceOf(BusinessException.class).hasMessageContaining("supplementary");
        verify(estimateService, never()).reviseEstimate(any(), any());

        job.setStatus(JobCardStatus.WAITING_FOR_APPROVAL);
        EstimateResponse revision = EstimateResponse.builder().id(101L).estimateType("REVISION").build();
        when(estimateService.reviseEstimate(job, "OEM pads instead")).thenReturn(revision);

        RevisionActionResponse result =
                service.requestEstimateRevision(job.getJobCardNumber(), reason("OEM pads instead"));

        assertThat(job.getStatus()).isEqualTo(JobCardStatus.ESTIMATE_PENDING);
        assertThat(result.getEstimate().getId()).isEqualTo(101L);
        verify(events).record(job, WorkflowEventAction.ESTIMATE_REVISION_REQUESTED, JobCardStatus.WAITING_FOR_APPROVAL,
                JobCardStatus.ESTIMATE_PENDING, "OEM pads instead", "ESTIMATE", 101L);
    }

    @Test
    void findingMidRepairCreatesAnInspectedComplaintAndAnEvent() {
        job.setStatus(JobCardStatus.REPAIR_IN_PROGRESS);
        when(complaintRepository.save(any())).thenAnswer(inv -> {
            Complaint c = inv.getArgument(0);
            ReflectionTestUtils.setField(c, "id", 55L);
            return c;
        });
        when(inspectionRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        RecordFindingRequest request = new RecordFindingRequest();
        request.setComplaint("Wiper blade torn");
        request.setRecommendedWork("Replace wiper blade");

        var result = service.recordFinding(10L, request);

        assertThat(result.getComplaintId()).isEqualTo(55L);
        verify(inspectionRepository).save(argThat(i -> i.getStatus() == InspectionStatus.COMPLETED
                && "Replace wiper blade".equals(i.getRecommendedWork())));
        verify(events).record(job, WorkflowEventAction.ADDITIONAL_FINDING_RECORDED, JobCardStatus.REPAIR_IN_PROGRESS,
                JobCardStatus.REPAIR_IN_PROGRESS, "Wiper blade torn", "COMPLAINT", 55L);

        job.setStatus(JobCardStatus.INVOICE_GENERATED);
        assertThatThrownBy(() -> service.recordFinding(10L, request)).hasMessageContaining("before the job is invoiced");
    }

    @Test
    void forwardTransitionsStillRefuseBackwardMovesSoRepeatedForwardCallsStayNoOps() {
        JobCardStatusValidator validator = new JobCardStatusValidator();
        assertThatThrownBy(() -> validator.validate(JobCardStatus.WAITING_FOR_APPROVAL, JobCardStatus.ESTIMATE_PENDING))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> validator.validate(JobCardStatus.READY_FOR_INVOICE, JobCardStatus.REPAIR_PENDING))
                .isInstanceOf(IllegalStateException.class);
        validator.validateRollback(JobCardStatus.READY_FOR_INVOICE, JobCardStatus.REPAIR_PENDING);
        assertThatThrownBy(() -> validator.validateRollback(JobCardStatus.DELIVERED, JobCardStatus.REPAIR_PENDING))
                .isInstanceOf(BusinessException.class);
    }
}
