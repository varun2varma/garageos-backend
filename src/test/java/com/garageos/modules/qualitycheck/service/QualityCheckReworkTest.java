package com.garageos.modules.qualitycheck.service;

import com.garageos.core.enums.*;
import com.garageos.core.exception.BusinessException;
import com.garageos.modules.estimate.repository.EstimateRepository;
import com.garageos.modules.identity.entity.User;
import com.garageos.modules.identity.repository.UserRepository;
import com.garageos.modules.jobassignment.entity.JobAssignment;
import com.garageos.modules.jobassignment.repository.JobAssignmentRepository;
import com.garageos.modules.jobcard.entity.JobCard;
import com.garageos.modules.jobcard.repository.JobCardRepository;
import com.garageos.modules.jobcard.service.JobCardWorkflowEventService;
import com.garageos.modules.qualitycheck.dto.request.CreateQualityCheckRequest;
import com.garageos.modules.qualitycheck.entity.QualityCheck;
import com.garageos.modules.qualitycheck.entity.QualityCheckAttempt;
import com.garageos.modules.qualitycheck.mapper.QualityCheckAttemptMapperImpl;
import com.garageos.modules.qualitycheck.mapper.QualityCheckMapperImpl;
import com.garageos.modules.qualitycheck.repository.QualityCheckAttemptRepository;
import com.garageos.modules.qualitycheck.repository.QualityCheckRepository;
import com.garageos.modules.qualitycheck.service.impl.QualityCheckServiceImpl;
import com.garageos.modules.repairtask.entity.RepairTask;
import com.garageos.modules.repairtask.repository.RepairTaskRepository;
import com.garageos.modules.repairtask.service.impl.RepairTaskReworkServiceImpl;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static com.garageos.support.RevisionTestData.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * QC rework (V98): failed attempts stay in history, the same technician keeps the work by default, cancelled tasks are
 * never revived, and a QC pass is blocked while a supplementary estimate awaits the customer (V97).
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class QualityCheckReworkTest {

    @Mock private QualityCheckRepository repository;
    @Mock private JobCardRepository jobCardRepository;
    @Mock private RepairTaskRepository repairTaskRepository;
    @Mock private QualityCheckAttemptRepository attemptRepository;
    @Mock private JobAssignmentRepository jobAssignmentRepository;
    @Mock private UserRepository userRepository;
    @Mock private EstimateRepository estimateRepository;
    @Mock private JobCardWorkflowEventService events;

    private QualityCheckServiceImpl service;
    private JobCard job;
    private QualityCheck qc;
    private final List<QualityCheckAttempt> attempts = new ArrayList<>();
    private final List<JobAssignment> savedAssignments = new ArrayList<>();

    private User ravi;
    private RepairTask brakeTask;
    private RepairTask serviceTask;
    private RepairTask declinedTask;
    private JobAssignment raviFirstAttempt;

    @BeforeEach
    void setUp() {
        service = new QualityCheckServiceImpl(repository, jobCardRepository, new QualityCheckMapperImpl(),
                repairTaskRepository);
        RepairTaskReworkServiceImpl rework =
                new RepairTaskReworkServiceImpl(repairTaskRepository, jobAssignmentRepository, userRepository);
        ReflectionTestUtils.setField(service, "reworkService", rework);
        ReflectionTestUtils.setField(service, "attemptRepository", attemptRepository);
        ReflectionTestUtils.setField(service, "attemptMapper", new QualityCheckAttemptMapperImpl());
        ReflectionTestUtils.setField(service, "workflowEventService", events);
        ReflectionTestUtils.setField(service, "estimateRepository", estimateRepository);

        actAs(7, "MANAGER");

        job = jobCard(JobCardStatus.QUALITY_CHECK);
        qc = new QualityCheck();
        ReflectionTestUtils.setField(qc, "id", 70L);
        qc.setJobCard(job);
        qc.setStatus(QualityCheckStatus.PENDING);
        when(repository.findByJobCardJobCardNumber(job.getJobCardNumber())).thenReturn(Optional.of(qc));
        when(jobCardRepository.findByJobCardNumber(job.getJobCardNumber())).thenReturn(Optional.of(job));

        when(attemptRepository.countByJobCardId(10L)).thenAnswer(inv -> (long) attempts.size());
        when(attemptRepository.save(any())).thenAnswer(inv -> {
            QualityCheckAttempt a = inv.getArgument(0);
            ReflectionTestUtils.setField(a, "id", 900L + attempts.size());
            attempts.add(a);
            return a;
        });
        when(attemptRepository.findByJobCardIdOrderByAttemptNumberAsc(10L)).thenAnswer(inv -> attempts);
        when(jobAssignmentRepository.save(any())).thenAnswer(inv -> {
            JobAssignment a = inv.getArgument(0);
            ReflectionTestUtils.setField(a, "id", 500L + savedAssignments.size());
            savedAssignments.add(a);
            return a;
        });

        ravi = new User();
        ReflectionTestUtils.setField(ravi, "id", 31L);

        raviFirstAttempt = new JobAssignment();
        ReflectionTestUtils.setField(raviFirstAttempt, "id", 400L);
        raviFirstAttempt.setUser(ravi);
        raviFirstAttempt.setJobCard(job);
        raviFirstAttempt.setGarage(job.getGarage());
        raviFirstAttempt.setAssignmentType(JobAssignmentType.TECHNICIAN);
        raviFirstAttempt.setStatus(JobAssignmentStatus.COMPLETED);
        LocalDateTime firstStart = LocalDateTime.of(2026, 12, 17, 10, 0);
        raviFirstAttempt.setStartedAt(firstStart);
        raviFirstAttempt.setCompletedAt(firstStart.plusHours(1));

        brakeTask = task(1L, RepairStatus.COMPLETED, raviFirstAttempt);
        serviceTask = task(2L, RepairStatus.COMPLETED, null);
        declinedTask = task(3L, RepairStatus.CANCELLED, null);
        raviFirstAttempt.setRepairTask(brakeTask);
        when(repairTaskRepository.findByJobCardIdOrderById(10L)).thenReturn(List.of(brakeTask, serviceTask, declinedTask));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private RepairTask task(Long id, RepairStatus status, JobAssignment assignment) {
        RepairTask t = RepairTask.builder().jobCard(job).status(status).jobAssignment(assignment).build();
        ReflectionTestUtils.setField(t, "id", id);
        t.setCompletedAt(status == RepairStatus.COMPLETED ? LocalDateTime.now() : null);
        return t;
    }

    private CreateQualityCheckRequest decision(String remarks) {
        return CreateQualityCheckRequest.builder().inspectedByUserId(7L).remarks(remarks).build();
    }

    @Test
    void failKeepsTheSameTechnicianOnAFreshAssignmentAndNeverRevivesCancelledTasks() {
        service.failQualityCheck(job.getJobCardNumber(), decision("Brake squeal persists"));

        assertThat(job.getStatus()).isEqualTo(JobCardStatus.REPAIR_PENDING);

        // Same mechanic: a new ASSIGNED assignment for Ravi he can accept again; the first attempt stays COMPLETED.
        assertThat(savedAssignments).hasSize(1);
        JobAssignment rework = savedAssignments.get(0);
        assertThat(rework.getUser()).isSameAs(ravi);
        assertThat(rework.getStatus()).isEqualTo(JobAssignmentStatus.ASSIGNED);
        assertThat(rework.getRemarks()).contains("Brake squeal persists");
        assertThat(brakeTask.getJobAssignment()).isSameAs(rework);
        assertThat(brakeTask.getStatus()).isEqualTo(RepairStatus.ASSIGNED);
        assertThat(raviFirstAttempt.getStatus()).isEqualTo(JobAssignmentStatus.COMPLETED);
        assertThat(raviFirstAttempt.getCompletedAt()).isNotNull();

        // Unassigned task: back to the manager.
        assertThat(serviceTask.getStatus()).isEqualTo(RepairStatus.PENDING);
        // Declined work stays cancelled.
        assertThat(declinedTask.getStatus()).isEqualTo(RepairStatus.CANCELLED);

        verify(events).record(eq(job), eq(WorkflowEventAction.QC_FAILED), eq(JobCardStatus.QUALITY_CHECK),
                eq(JobCardStatus.REPAIR_PENDING), eq("Brake squeal persists"), eq("QUALITY_CHECK_ATTEMPT"), any());
    }

    @Test
    void failCanReworkOnlyTheNamedTasks() {
        CreateQualityCheckRequest request = decision("Only the brakes");
        request.setReworkRepairTaskIds(List.of(1L));

        service.failQualityCheck(job.getJobCardNumber(), request);

        assertThat(brakeTask.getStatus()).isEqualTo(RepairStatus.ASSIGNED);
        assertThat(serviceTask.getStatus()).isEqualTo(RepairStatus.COMPLETED);
    }

    @Test
    void reworkingACancelledTaskExplicitlyIsRefused() {
        CreateQualityCheckRequest request = decision("x");
        request.setReworkRepairTaskIds(List.of(3L));

        assertThatThrownBy(() -> service.failQualityCheck(job.getJobCardNumber(), request))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("cancelled");
    }

    @Test
    void failedAttemptStaysInHistoryAfterQcIsRestartedAndPassed() {
        service.failQualityCheck(job.getJobCardNumber(), decision("Brake squeal persists"));

        // Rework done, QC restarted: the current row is reset (existing behaviour)...
        job.setStatus(JobCardStatus.QUALITY_CHECK);
        when(repository.findByJobCardId(10L)).thenReturn(Optional.of(qc));
        service.createQualityCheck(job);
        assertThat(qc.getRemarks()).isNull();

        // ...but the failed attempt is still there, and the pass becomes attempt 2.
        var passed = service.passQualityCheck(job.getJobCardNumber(), decision("Passed after rework"));

        assertThat(passed.getAttemptCount()).isEqualTo(2);
        var history = service.getAttempts(job.getJobCardNumber());
        assertThat(history).extracting("attemptNumber").containsExactly(1, 2);
        assertThat(history).extracting("result").containsExactly("FAILED", "PASSED");
        assertThat(history.get(0).getRemarks()).isEqualTo("Brake squeal persists");
        assertThat(job.getStatus()).isEqualTo(JobCardStatus.READY_FOR_INVOICE);
    }

    @Test
    void qcPassIsBlockedWhileASupplementaryEstimateAwaitsTheCustomer() {
        when(estimateRepository.existsByJobCardIdAndEstimateTypeAndStatusIn(eq(10L), eq(EstimateType.SUPPLEMENTARY), any()))
                .thenReturn(true);

        assertThatThrownBy(() -> service.passQualityCheck(job.getJobCardNumber(), decision("ok")))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("supplementary estimate is awaiting");
        assertThat(job.getStatus()).isEqualTo(JobCardStatus.QUALITY_CHECK);
        assertThat(attempts).isEmpty();
    }

    @Test
    void qcFailIsStillAllowedWhileASupplementaryIsPending() {
        when(estimateRepository.existsByJobCardIdAndEstimateTypeAndStatusIn(anyLong(), any(), any())).thenReturn(true);

        service.failQualityCheck(job.getJobCardNumber(), decision("still noisy"));

        assertThat(job.getStatus()).isEqualTo(JobCardStatus.REPAIR_PENDING);
    }
}
