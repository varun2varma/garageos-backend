package com.garageos.modules.jobassignment.service;

import com.garageos.core.enums.JobAssignmentStatus;
import com.garageos.core.enums.JobAssignmentType;
import com.garageos.core.enums.JobCardStatus;
import com.garageos.core.enums.RepairStatus;
import com.garageos.core.exception.BusinessException;
import com.garageos.modules.estimateitem.repository.EstimateItemRepository;
import com.garageos.modules.garage.repository.GarageRepository;
import com.garageos.modules.identity.entity.User;
import com.garageos.modules.identity.repository.UserRepository;
import com.garageos.modules.jobassignment.dto.request.CompleteJobRequest;
import com.garageos.modules.jobassignment.entity.JobAssignment;
import com.garageos.modules.jobassignment.mapper.JobAssignmentMapper;
import com.garageos.modules.jobassignment.repository.JobAssignmentRepository;
import com.garageos.modules.jobassignment.service.impl.JobAssignmentServiceImpl;
import com.garageos.modules.jobcard.entity.JobCard;
import com.garageos.modules.jobcard.repository.JobCardRepository;
import com.garageos.modules.jobcard.validator.JobCardStatusValidator;
import com.garageos.modules.qualitycheck.service.QualityCheckService;
import com.garageos.modules.repairtask.entity.RepairTask;
import com.garageos.modules.repairtask.repository.RepairTaskRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.Optional;

import static com.garageos.support.RevisionTestData.jobCard;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/** Approved 2026-12-17: actual hours are stored on completion (typed, else elapsed); rework keeps both attempts. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class CompleteJobActualHoursTest {

    @Mock private JobAssignmentRepository jobAssignmentRepository;
    @Mock private JobAssignmentMapper mapper;
    @Mock private JobCardRepository jobCardRepository;
    @Mock private EstimateItemRepository estimateItemRepository;
    @Mock private UserRepository userRepository;
    @Mock private GarageRepository garageRepository;
    @Mock private RepairTaskRepository repairTaskRepository;
    @Mock private QualityCheckService qualityCheckService;

    private JobAssignmentServiceImpl service;
    private JobAssignment assignment;

    @BeforeEach
    void setUp() {
        service = new JobAssignmentServiceImpl(jobAssignmentRepository, mapper, jobCardRepository,
                estimateItemRepository, userRepository, garageRepository, repairTaskRepository,
                new JobCardStatusValidator(), qualityCheckService);
        assignment = assignmentStartedHoursAgo(800L, 2);
        when(jobAssignmentRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(repairTaskRepository.countByJobCardIdAndStatusNot(any(), any())).thenReturn(2L);
        when(repairTaskRepository.countByJobCardIdAndStatus(any(), any())).thenReturn(1L);
    }

    private JobAssignment assignmentStartedHoursAgo(Long id, int hoursAgo) {
        JobCard job = jobCard(JobCardStatus.REPAIR_IN_PROGRESS);
        User tech = new User();
        ReflectionTestUtils.setField(tech, "id", 31L);
        RepairTask task = RepairTask.builder().jobCard(job).status(RepairStatus.IN_PROGRESS).build();
        JobAssignment a = new JobAssignment();
        ReflectionTestUtils.setField(a, "id", id);
        a.setUser(tech);
        a.setJobCard(job);
        a.setRepairTask(task);
        a.setAssignmentType(JobAssignmentType.TECHNICIAN);
        a.setStatus(JobAssignmentStatus.IN_PROGRESS);
        a.setStartedAt(LocalDateTime.now().minusHours(hoursAgo));
        when(jobAssignmentRepository.findById(id)).thenReturn(Optional.of(a));
        return a;
    }

    private static CompleteJobRequest hours(Double hours) {
        CompleteJobRequest r = new CompleteJobRequest();
        r.setActualHours(hours);
        r.setRemarks("done");
        return r;
    }

    @Test
    void typedHoursAreStoredWithRemarks() {
        service.completeJob(800L, hours(1.256), 31L);

        assertThat(assignment.getActualHours()).isEqualTo(1.26);
        assertThat(assignment.getRemarks()).isEqualTo("done");
        assertThat(assignment.getStatus()).isEqualTo(JobAssignmentStatus.COMPLETED);
    }

    @Test
    void withoutTypedHoursTheElapsedTimeIsStored() {
        service.completeJob(800L, hours(null), 31L);

        assertThat(assignment.getActualHours()).isCloseTo(2.0, within(0.02));
    }

    @Test
    void hoursOutsideZeroToTwentyFourAreRefusedAndNothingIsCompleted() {
        assertThatThrownBy(() -> service.completeJob(800L, hours(0.0), 31L))
                .isInstanceOf(BusinessException.class).hasMessageContaining("at most 24");
        assertThatThrownBy(() -> service.completeJob(800L, hours(25.0), 31L))
                .isInstanceOf(BusinessException.class);
        assertThat(assignment.getStatus()).isEqualTo(JobAssignmentStatus.IN_PROGRESS);
        assertThat(assignment.getActualHours()).isNull();
    }

    @Test
    void reworkIsASeparateAssignmentSoTheFirstAttemptsHoursAreKept() {
        service.completeJob(800L, hours(1.5), 31L);
        JobAssignment rework = assignmentStartedHoursAgo(801L, 1);

        service.completeJob(801L, hours(0.75), 31L);

        assertThat(assignment.getActualHours()).isEqualTo(1.5);
        assertThat(rework.getActualHours()).isEqualTo(0.75);
    }
}
