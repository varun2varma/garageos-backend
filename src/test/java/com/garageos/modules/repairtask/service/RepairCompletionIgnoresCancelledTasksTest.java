package com.garageos.modules.repairtask.service;

import com.garageos.core.enums.JobCardStatus;
import com.garageos.core.enums.RepairStatus;
import com.garageos.modules.complaint.repository.ComplaintRepository;
import com.garageos.modules.estimate.entity.Estimate;
import com.garageos.modules.estimateitem.entity.EstimateItem;
import com.garageos.modules.estimateitem.repository.EstimateItemRepository;
import com.garageos.modules.complaint.entity.Complaint;
import com.garageos.modules.identity.repository.UserRepository;
import com.garageos.modules.jobassignment.repository.JobAssignmentRepository;
import com.garageos.modules.jobassignment.service.JobAssignmentService;
import com.garageos.modules.jobcard.entity.JobCard;
import com.garageos.modules.jobcard.repository.JobCardRepository;
import com.garageos.modules.jobcard.validator.JobCardStatusValidator;
import com.garageos.modules.qualitycheck.service.QualityCheckService;
import com.garageos.modules.repairtask.entity.RepairTask;
import com.garageos.modules.repairtask.mapper.RepairTaskMapper;
import com.garageos.modules.repairtask.repository.RepairTaskRepository;
import com.garageos.modules.repairtask.service.impl.RepairTaskServiceImpl;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;

import static com.garageos.support.RevisionTestData.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class RepairCompletionIgnoresCancelledTasksTest {

    @Mock private RepairTaskRepository repository;
    @Mock private EstimateItemRepository estimateItemRepository;
    @Mock private JobCardRepository jobCardRepository;
    @Mock private RepairTaskMapper mapper;
    @Mock private QualityCheckService qualityCheckService;
    @Mock private JobAssignmentService jobAssignmentService;
    @Mock private JobAssignmentRepository jobAssignmentRepository;
    @Mock private UserRepository userRepository;
    @Mock private ComplaintRepository complaintRepository;

    private RepairTaskServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new RepairTaskServiceImpl(repository, estimateItemRepository, jobCardRepository, mapper,
                qualityCheckService, new JobCardStatusValidator(), jobAssignmentService, jobAssignmentRepository,
                userRepository, complaintRepository);
        actAs(7, "MANAGER");
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void lastRealTaskCompletingCompletesTheRepairEvenWithACancelledTask() {
        JobCard job = jobCard(JobCardStatus.REPAIR_IN_PROGRESS);
        RepairTask task = RepairTask.builder().jobCard(job).status(RepairStatus.IN_PROGRESS).build();
        ReflectionTestUtils.setField(task, "id", 1L);
        when(repository.findById(1L)).thenReturn(Optional.of(task));
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        // 3 tasks on the job: this one, one already completed, one CANCELLED (declined by the customer).
        when(repository.countByJobCardId(10L)).thenReturn(3L);
        when(repository.countByJobCardIdAndStatusNot(10L, RepairStatus.CANCELLED)).thenReturn(2L);
        when(repository.countByJobCardIdAndStatus(10L, RepairStatus.COMPLETED)).thenReturn(2L);

        service.completeRepair(1L);

        assertThat(job.getStatus()).isEqualTo(JobCardStatus.REPAIR_COMPLETED);
    }

    @Test
    void supplementaryApprovalCreatesItsOwnTaskEvenForAComplaintTheOriginalCovered() {
        JobCard job = jobCard(JobCardStatus.QUALITY_CHECK);
        Complaint brakes = new Complaint();
        ReflectionTestUtils.setField(brakes, "id", 5L);
        Estimate supplementary = estimate(2, job, com.garageos.core.enums.EstimateType.SUPPLEMENTARY,
                com.garageos.core.enums.EstimateStatus.APPROVED);
        EstimateItem kept = item(21, supplementary, true);
        kept.setComplaint(brakes);
        EstimateItem declined = item(22, supplementary, false);
        Complaint ac = new Complaint();
        ReflectionTestUtils.setField(ac, "id", 6L);
        declined.setComplaint(ac);
        when(estimateItemRepository.findByEstimateId(2L)).thenReturn(List.of(kept, declined));
        when(repository.existsByJobCardIdAndComplaintId(10L, 5L)).thenReturn(true); // the original's task
        when(repository.existsByJobCardIdAndComplaintIdAndEstimateItemEstimateId(10L, 5L, 2L)).thenReturn(false);
        when(complaintRepository.findById(5L)).thenReturn(Optional.of(brakes));

        service.createRepairTasks(supplementary);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<RepairTask>> saved = ArgumentCaptor.forClass(List.class);
        verify(repository).saveAll(saved.capture());
        assertThat(saved.getValue()).hasSize(1);
        assertThat(saved.getValue().get(0).getComplaint()).isSameAs(brakes);
        assertThat(saved.getValue().get(0).getEstimateItem()).isSameAs(kept);
    }
}
