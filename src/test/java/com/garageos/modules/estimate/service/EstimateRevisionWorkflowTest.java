package com.garageos.modules.estimate.service;

import com.garageos.core.enums.EstimateStatus;
import com.garageos.core.enums.EstimateType;
import com.garageos.core.enums.JobCardStatus;
import com.garageos.core.enums.WorkflowEventAction;
import com.garageos.core.exception.BusinessException;
import com.garageos.core.security.GarageScope;
import com.garageos.modules.customer.repository.CustomerRepository;
import com.garageos.modules.estimate.dto.request.CreateEstimateRequest;
import com.garageos.modules.estimate.dto.request.CreateSupplementaryEstimateRequest;
import com.garageos.modules.estimate.dto.response.EstimateResponse;
import com.garageos.modules.estimate.entity.Estimate;
import com.garageos.modules.estimate.mapper.EstimateMapperImpl;
import com.garageos.modules.estimate.repository.EstimateRepository;
import com.garageos.modules.estimate.service.impl.EstimateServiceImpl;
import com.garageos.modules.estimateitem.entity.EstimateItem;
import com.garageos.modules.estimateitem.repository.EstimateItemRepository;
import com.garageos.modules.inspection.repository.InspectionRepository;
import com.garageos.modules.inspectionfinding.repository.InspectionFindingRepository;
import com.garageos.modules.jobcard.entity.JobCard;
import com.garageos.modules.jobcard.repository.JobCardRepository;
import com.garageos.modules.jobcard.service.JobCardWorkflowEventService;
import com.garageos.modules.jobcard.validator.JobCardStatusValidator;
import com.garageos.modules.repairtask.service.RepairTaskService;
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

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static com.garageos.support.RevisionTestData.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Supplementary estimates, estimate revisions and the multiple-estimates-per-job-card rules (V97).
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class EstimateRevisionWorkflowTest {

    @Mock private EstimateRepository estimateRepository;
    @Mock private JobCardRepository jobCardRepository;
    @Mock private InspectionRepository inspectionRepository;
    @Mock private EstimateItemRepository estimateItemRepository;
    @Mock private InspectionFindingRepository inspectionFindingRepository;
    @Mock private RepairTaskService repairTaskService;
    @Mock private CustomerRepository customerRepository;
    @Mock private GarageScope garageScope;
    @Mock private JobCardWorkflowEventService events;

    private EstimateServiceImpl service;
    private final List<Estimate> jobEstimates = new ArrayList<>();

    @BeforeEach
    void setUp() {
        service = new EstimateServiceImpl(estimateRepository, jobCardRepository, new EstimateMapperImpl(),
                inspectionRepository, estimateItemRepository, inspectionFindingRepository, repairTaskService,
                customerRepository, new JobCardStatusValidator());
        ReflectionTestUtils.setField(service, "garageScope", garageScope);
        ReflectionTestUtils.setField(service, "workflowEventService", events);

        // The multi-estimate aware lookups are default methods on the repository: run the real ones.
        when(estimateRepository.findByJobCardIdOrderByIdAsc(10L)).thenAnswer(inv -> new ArrayList<>(jobEstimates));
        when(estimateRepository.findByJobCardId(anyLong())).thenCallRealMethod();
        when(estimateRepository.findByJobCardIdForUpdate(anyLong())).thenCallRealMethod();
        when(estimateRepository.findByIdForUpdate(anyLong())).thenAnswer(inv -> find(inv.getArgument(0)));
        when(estimateRepository.findById(anyLong())).thenAnswer(inv -> find(inv.getArgument(0)));
        when(estimateRepository.save(any(Estimate.class))).thenAnswer(inv -> {
            Estimate e = inv.getArgument(0);
            if (e.getId() == null) {
                ReflectionTestUtils.setField(e, "id", 100L + jobEstimates.size());
                jobEstimates.add(e);
            }
            return e;
        });
        when(estimateRepository.findByJobCardIdAndEstimateTypeAndStatusInOrderByIdAsc(eq(10L), eq(EstimateType.SUPPLEMENTARY), any()))
                .thenAnswer(inv -> jobEstimates.stream()
                        .filter(Estimate::isSupplementary)
                        .filter(e -> ((java.util.Collection<?>) inv.getArgument(2)).contains(e.getStatus()))
                        .toList());
        when(estimateRepository.countByJobCardIdAndEstimateType(10L, EstimateType.SUPPLEMENTARY))
                .thenAnswer(inv -> jobEstimates.stream().filter(Estimate::isSupplementary).count());

        when(garageScope.principal()).thenAnswer(inv -> GarageScope.currentOrNull());
        when(garageScope.hasRole(any(), any())).thenAnswer(inv -> {
            var p = (com.garageos.modules.identity.security.principal.GarageUserPrincipal) inv.getArgument(0);
            return p.getRoles().contains(((Enum<?>) inv.getArgument(1)).name());
        });
        when(garageScope.canAccessGarage(any(), eq(GARAGE_ID))).thenReturn(true);
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private Optional<Estimate> find(Long id) {
        return jobEstimates.stream().filter(e -> id.equals(e.getId())).findFirst();
    }

    private Estimate seed(long id, JobCard job, EstimateType type, EstimateStatus status) {
        Estimate e = estimate(id, job, type, status);
        jobEstimates.add(e);
        return e;
    }

    // ---------------------------------------------------------------------------------------------------------
    // Multiple estimates per job card
    // ---------------------------------------------------------------------------------------------------------

    @Test
    void primaryEstimateIsTheApprovedOriginalEvenWithSupplementaryAndSupersededRows() {
        JobCard job = jobCard(JobCardStatus.REPAIR_IN_PROGRESS);
        Estimate superseded = estimate(1, job, EstimateType.ORIGINAL, EstimateStatus.SUPERSEDED);
        Estimate approved = estimate(2, job, EstimateType.REVISION, EstimateStatus.APPROVED);
        Estimate supplementary = estimate(3, job, EstimateType.SUPPLEMENTARY, EstimateStatus.WAITING_FOR_APPROVAL);

        assertThat(EstimateRepository.primaryOf(List.of(superseded, approved, supplementary))).contains(approved);
        assertThat(EstimateRepository.primaryOf(List.of(superseded, estimate(4, job, EstimateType.REVISION,
                EstimateStatus.DRAFT)))).map(Estimate::getId).contains(4L);
        assertThat(EstimateRepository.primaryOf(List.of())).isEmpty();
    }

    @Test
    void lookupByJobCardWithSeveralEstimatesNeverFailsAndReturnsThePrimary() {
        actAs(7, "MANAGER");
        JobCard job = jobCard(JobCardStatus.QUALITY_CHECK);
        seed(1, job, EstimateType.ORIGINAL, EstimateStatus.APPROVED);
        seed(2, job, EstimateType.SUPPLEMENTARY, EstimateStatus.WAITING_FOR_APPROVAL);
        seed(3, job, EstimateType.SUPPLEMENTARY, EstimateStatus.APPROVED);

        EstimateResponse primary = service.getEstimateByJobCard(10L);

        assertThat(primary.getId()).isEqualTo(1L);
        assertThat(primary.getEstimateType()).isEqualTo("ORIGINAL");
        assertThat(estimateRepository.findByJobCardIdForUpdate(10L)).map(Estimate::getId).contains(1L);
    }

    @Test
    void aSecondOriginalEstimateIsRefused() {
        actAs(7, "MANAGER");
        JobCard job = jobCard(JobCardStatus.ESTIMATE_PENDING);
        when(jobCardRepository.findById(10L)).thenReturn(Optional.of(job));
        seed(1, job, EstimateType.ORIGINAL, EstimateStatus.DRAFT);

        CreateEstimateRequest request = new CreateEstimateRequest();
        request.setJobCardId(10L);

        assertThatThrownBy(() -> service.createEstimate(request))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("already has an estimate");
        assertThat(jobEstimates).hasSize(1);
    }

    @Test
    void aFirstEstimateIsStillCreatedAsOriginal() {
        actAs(7, "MANAGER");
        JobCard job = jobCard(JobCardStatus.ESTIMATE_PENDING);
        when(jobCardRepository.findById(10L)).thenReturn(Optional.of(job));

        CreateEstimateRequest request = new CreateEstimateRequest();
        request.setJobCardId(10L);

        EstimateResponse created = service.createEstimate(request);

        assertThat(created.getEstimateType()).isEqualTo("ORIGINAL");
        assertThat(created.getStatus()).isEqualTo("DRAFT");
    }

    // ---------------------------------------------------------------------------------------------------------
    // Supplementary estimates
    // ---------------------------------------------------------------------------------------------------------

    private CreateSupplementaryEstimateRequest reason(String reason) {
        CreateSupplementaryEstimateRequest r = new CreateSupplementaryEstimateRequest();
        r.setReason(reason);
        return r;
    }

    @Test
    void supplementaryEstimateLinksToTheApprovedOriginalWhichStaysUntouched() {
        actAs(7, "SERVICE_ADVISOR");
        JobCard job = jobCard(JobCardStatus.REPAIR_IN_PROGRESS);
        Estimate original = seed(1, job, EstimateType.ORIGINAL, EstimateStatus.APPROVED);

        EstimateResponse supplementary = service.createSupplementaryEstimate(1L, reason("Wiper blade torn"));

        assertThat(supplementary.getEstimateType()).isEqualTo("SUPPLEMENTARY");
        assertThat(supplementary.getParentEstimateId()).isEqualTo(1L);
        assertThat(supplementary.getRevisionNumber()).isEqualTo(1);
        assertThat(supplementary.getRevisionReason()).isEqualTo("Wiper blade torn");
        assertThat(supplementary.getStatus()).isEqualTo("DRAFT");
        assertThat(original.getStatus()).isEqualTo(EstimateStatus.APPROVED);
        verify(events).record(eq(job), eq(WorkflowEventAction.SUPPLEMENTARY_ESTIMATE_CREATED), any(), any(),
                eq("Wiper blade torn"), eq("ESTIMATE"), eq(supplementary.getId()));
    }

    @Test
    void supplementaryNeedsAnApprovedOriginalAStageBeforeInvoicingAReasonAndOnlyOneOpenAtATime() {
        actAs(7, "MANAGER");
        JobCard job = jobCard(JobCardStatus.WAITING_FOR_APPROVAL);
        Estimate original = seed(1, job, EstimateType.ORIGINAL, EstimateStatus.WAITING_FOR_APPROVAL);

        assertThatThrownBy(() -> service.createSupplementaryEstimate(1L, reason("x")))
                .hasMessageContaining("after the estimate is approved");

        original.setStatus(EstimateStatus.APPROVED);
        job.setStatus(JobCardStatus.INVOICE_GENERATED);
        assertThatThrownBy(() -> service.createSupplementaryEstimate(1L, reason("x")))
                .hasMessageContaining("before it is invoiced");

        job.setStatus(JobCardStatus.QUALITY_CHECK);
        assertThatThrownBy(() -> service.createSupplementaryEstimate(1L, reason("  ")))
                .hasMessageContaining("reason");

        service.createSupplementaryEstimate(1L, reason("New part found at QC"));
        assertThatThrownBy(() -> service.createSupplementaryEstimate(1L, reason("another")))
                .hasMessageContaining("already open");
    }

    @Test
    void technicianCannotCreateASupplementaryEstimate() {
        actAs(9, "TECHNICIAN");
        JobCard job = jobCard(JobCardStatus.REPAIR_IN_PROGRESS);
        seed(1, job, EstimateType.ORIGINAL, EstimateStatus.APPROVED);

        assertThatThrownBy(() -> service.createSupplementaryEstimate(1L, reason("x")))
                .isInstanceOf(org.springframework.security.access.AccessDeniedException.class);
    }

    @Test
    void partialApprovalOfSupplementaryCreatesWorkOnlyForKeptLinesAndSendsQcBackToRepair() {
        JobCard job = jobCard(JobCardStatus.QUALITY_CHECK);
        Estimate original = seed(1, job, EstimateType.ORIGINAL, EstimateStatus.APPROVED);
        Estimate supplementary = seed(2, job, EstimateType.SUPPLEMENTARY, EstimateStatus.WAITING_FOR_APPROVAL);
        supplementary.setParentEstimateId(1L);
        EstimateItem kept = item(21, supplementary, true);
        EstimateItem declined = item(22, supplementary, false);
        when(estimateItemRepository.findByEstimateId(2L)).thenReturn(List.of(kept, declined));
        actAs(60, "CUSTOMER");
        when(customerRepository.findByMobileNumber(CUSTOMER_MOBILE)).thenReturn(Optional.of(job.getCustomer()));

        EstimateResponse approved = service.approveEstimate(2L);

        assertThat(approved.getStatus()).isEqualTo("APPROVED");
        verify(repairTaskService).createRepairTasks(supplementary);
        assertThat(job.getStatus()).isEqualTo(JobCardStatus.REPAIR_PENDING);
        assertThat(original.getStatus()).isEqualTo(EstimateStatus.APPROVED);
        assertThat(declined.getSelected()).isFalse();
        verify(events).record(eq(job), eq(WorkflowEventAction.SUPPLEMENTARY_ESTIMATE_APPROVED),
                eq(JobCardStatus.QUALITY_CHECK), eq(JobCardStatus.REPAIR_PENDING), any(), eq("ESTIMATE"), eq(2L));
    }

    @Test
    void supplementaryApprovedDuringRepairKeepsTheJobInRepair() {
        JobCard job = jobCard(JobCardStatus.REPAIR_IN_PROGRESS);
        seed(1, job, EstimateType.ORIGINAL, EstimateStatus.APPROVED);
        Estimate supplementary = seed(2, job, EstimateType.SUPPLEMENTARY, EstimateStatus.WAITING_FOR_APPROVAL);
        when(estimateItemRepository.findByEstimateId(2L)).thenReturn(List.of(item(21, supplementary, true)));
        actAs(60, "CUSTOMER");
        when(customerRepository.findByMobileNumber(CUSTOMER_MOBILE)).thenReturn(Optional.of(job.getCustomer()));

        service.approveEstimate(2L);

        assertThat(job.getStatus()).isEqualTo(JobCardStatus.REPAIR_IN_PROGRESS);
        verify(repairTaskService).createRepairTasks(supplementary);
    }

    @Test
    void approvingASupplementaryWithEveryLineRemovedIsADeclineAndCreatesNoWork() {
        JobCard job = jobCard(JobCardStatus.QUALITY_CHECK);
        seed(1, job, EstimateType.ORIGINAL, EstimateStatus.APPROVED);
        Estimate supplementary = seed(2, job, EstimateType.SUPPLEMENTARY, EstimateStatus.WAITING_FOR_APPROVAL);
        when(estimateItemRepository.findByEstimateId(2L)).thenReturn(List.of(item(21, supplementary, false)));
        actAs(60, "CUSTOMER");
        when(customerRepository.findByMobileNumber(CUSTOMER_MOBILE)).thenReturn(Optional.of(job.getCustomer()));

        EstimateResponse result = service.approveEstimate(2L);

        assertThat(result.getStatus()).isEqualTo("REJECTED");
        verify(repairTaskService, never()).createRepairTasks(any());
        assertThat(job.getStatus()).isEqualTo(JobCardStatus.QUALITY_CHECK);
        verify(events).record(eq(job), eq(WorkflowEventAction.SUPPLEMENTARY_ESTIMATE_DECLINED), any(), any(),
                any(), eq("ESTIMATE"), eq(2L));
    }

    @Test
    void customerDeclinesASupplementaryWithoutTouchingTheJobOrTheOriginal() {
        JobCard job = jobCard(JobCardStatus.REPAIR_IN_PROGRESS);
        Estimate original = seed(1, job, EstimateType.ORIGINAL, EstimateStatus.APPROVED);
        seed(2, job, EstimateType.SUPPLEMENTARY, EstimateStatus.WAITING_FOR_APPROVAL);
        actAs(60, "CUSTOMER");
        when(customerRepository.findByMobileNumber(CUSTOMER_MOBILE)).thenReturn(Optional.of(job.getCustomer()));

        EstimateResponse rejected = service.rejectEstimate(2L);

        assertThat(rejected.getStatus()).isEqualTo("REJECTED");
        assertThat(original.getStatus()).isEqualTo(EstimateStatus.APPROVED);
        assertThat(job.getStatus()).isEqualTo(JobCardStatus.REPAIR_IN_PROGRESS);
        verify(repairTaskService, never()).createRepairTasks(any());
    }

    @Test
    void anApprovedEstimateCanNoLongerBeRejectedByTheCustomer() {
        JobCard job = jobCard(JobCardStatus.REPAIR_IN_PROGRESS);
        Estimate original = seed(1, job, EstimateType.ORIGINAL, EstimateStatus.APPROVED);
        actAs(60, "CUSTOMER");
        when(customerRepository.findByMobileNumber(CUSTOMER_MOBILE)).thenReturn(Optional.of(job.getCustomer()));

        assertThatThrownBy(() -> service.rejectEstimate(1L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("already been approved");
        assertThat(original.getStatus()).isEqualTo(EstimateStatus.APPROVED);
    }

    // ---------------------------------------------------------------------------------------------------------
    // Revisions
    // ---------------------------------------------------------------------------------------------------------

    @Test
    void revisionCopiesEveryLineSupersedesTheOldVersionAndTheOldVersionCanNoLongerBeApproved() {
        actAs(7, "MANAGER");
        JobCard job = jobCard(JobCardStatus.WAITING_FOR_APPROVAL);
        Estimate v1 = seed(1, job, EstimateType.ORIGINAL, EstimateStatus.WAITING_FOR_APPROVAL);
        when(estimateItemRepository.findByEstimateId(1L)).thenReturn(List.of(item(11, v1, true), item(12, v1, false)));

        EstimateResponse v2 = service.reviseEstimate(job, "Customer asked for OEM pads");

        assertThat(v2.getEstimateType()).isEqualTo("REVISION");
        assertThat(v2.getParentEstimateId()).isEqualTo(1L);
        assertThat(v2.getRevisionNumber()).isEqualTo(1);
        assertThat(v2.getStatus()).isEqualTo("DRAFT");
        assertThat(v1.getStatus()).isEqualTo(EstimateStatus.SUPERSEDED);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<EstimateItem>> copies = ArgumentCaptor.forClass(List.class);
        verify(estimateItemRepository).saveAll(copies.capture());
        assertThat(copies.getValue()).hasSize(2)
                .allSatisfy(copy -> {
                    assertThat(copy.getEstimate().getId()).isEqualTo(v2.getId());
                    assertThat(copy.getSelected()).isTrue();
                });

        actAs(60, "CUSTOMER");
        when(customerRepository.findByMobileNumber(CUSTOMER_MOBILE)).thenReturn(Optional.of(job.getCustomer()));
        assertThatThrownBy(() -> service.approveEstimate(1L)).hasMessageContaining("replaced by a newer revision");
        assertThat(service.getEstimateByJobCard(10L).getId()).isEqualTo(v2.getId());
    }

    @Test
    void anApprovedEstimateCannotBeRevised() {
        actAs(7, "MANAGER");
        JobCard job = jobCard(JobCardStatus.REPAIR_PENDING);
        seed(1, job, EstimateType.ORIGINAL, EstimateStatus.APPROVED);

        assertThatThrownBy(() -> service.reviseEstimate(job, "x"))
                .hasMessageContaining("supplementary");
    }
}
