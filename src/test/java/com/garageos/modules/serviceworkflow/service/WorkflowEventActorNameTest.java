package com.garageos.modules.serviceworkflow.service;

import com.garageos.core.enums.JobCardStatus;
import com.garageos.core.enums.WorkflowEventAction;
import com.garageos.core.exception.ResourceNotFoundException;
import com.garageos.core.security.GarageScope;
import com.garageos.modules.complaint.repository.ComplaintRepository;
import com.garageos.modules.estimate.repository.EstimateRepository;
import com.garageos.modules.estimate.service.EstimateService;
import com.garageos.modules.identity.entity.User;
import com.garageos.modules.identity.repository.UserRepository;
import com.garageos.modules.inspection.repository.InspectionRepository;
import com.garageos.modules.jobcard.dto.response.JobCardWorkflowEventResponse;
import com.garageos.modules.jobcard.entity.JobCard;
import com.garageos.modules.jobcard.entity.JobCardWorkflowEvent;
import com.garageos.modules.jobcard.mapper.JobCardWorkflowEventMapperImpl;
import com.garageos.modules.jobcard.repository.JobCardRepository;
import com.garageos.modules.jobcard.service.JobCardWorkflowEventService;
import com.garageos.modules.jobcard.validator.JobCardStatusValidator;
import com.garageos.modules.repairtask.service.RepairTaskReworkService;
import com.garageos.modules.serviceworkflow.service.impl.JobRevisionServiceImpl;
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

import java.util.List;
import java.util.Optional;

import static com.garageos.support.RevisionTestData.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/** GET /workflow/{jobCardNumber}/events resolves actorName server-side from actorUserId. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class WorkflowEventActorNameTest {

    @Mock private JobCardRepository jobCardRepository;
    @Mock private ComplaintRepository complaintRepository;
    @Mock private InspectionRepository inspectionRepository;
    @Mock private EstimateRepository estimateRepository;
    @Mock private EstimateService estimateService;
    @Mock private RepairTaskReworkService reworkService;
    @Mock private JobCardWorkflowEventService events;
    @Mock private GarageScope garageScope;
    @Mock private UserRepository userRepository;

    private JobRevisionServiceImpl service;
    private JobCard job;

    @BeforeEach
    void setUp() {
        service = new JobRevisionServiceImpl(jobCardRepository, complaintRepository, inspectionRepository,
                estimateRepository, estimateService, reworkService, events, new JobCardWorkflowEventMapperImpl(),
                new JobCardStatusValidator(), garageScope);
        ReflectionTestUtils.setField(service, "userRepository", userRepository);
        job = jobCard(JobCardStatus.READY_FOR_INVOICE);
        when(jobCardRepository.findByJobCardNumber(job.getJobCardNumber())).thenReturn(Optional.of(job));
        when(garageScope.allowedGarageIds(any())).thenReturn(java.util.Set.of(GARAGE_ID));
        when(events.history(10L)).thenReturn(List.of(
                event(1L, 7L, "MANAGER,USER"),
                event(2L, 404L, "MANAGER"),
                event(3L, null, null)));
        User manager = new User();
        ReflectionTestUtils.setField(manager, "id", 7L);
        manager.setFirstName("Ravi");
        manager.setLastName("Kumar");
        when(userRepository.findAllById(any())).thenReturn(List.of(manager));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private JobCardWorkflowEvent event(Long id, Long actorUserId, String actorRole) {
        JobCardWorkflowEvent e = new JobCardWorkflowEvent();
        ReflectionTestUtils.setField(e, "id", id);
        e.setJobCardId(10L);
        e.setAction(WorkflowEventAction.QC_FAILED);
        e.setActorUserId(actorUserId);
        e.setActorRole(actorRole);
        return e;
    }

    @Test
    void knownActorsGetTheirFullNameAndUnknownOrMissingActorsStayNull() {
        actAs(7, "MANAGER");

        List<JobCardWorkflowEventResponse> history = service.getEvents(job.getJobCardNumber());

        assertThat(history).extracting(JobCardWorkflowEventResponse::getActorName)
                .containsExactly("Ravi Kumar", null, null);
        // The stored role list is still returned unchanged.
        assertThat(history.get(0).getActorRole()).isEqualTo("MANAGER,USER");
    }

    @Test
    void historyIsStillStaffOnly() {
        when(garageScope.allowedGarageIds(any())).thenReturn(java.util.Set.of(99L));
        actAs(7, "MANAGER");

        assertThatThrownBy(() -> service.getEvents(job.getJobCardNumber()))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}
