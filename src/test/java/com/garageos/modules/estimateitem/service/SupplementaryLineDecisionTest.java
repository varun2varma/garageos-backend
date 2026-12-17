package com.garageos.modules.estimateitem.service;

import com.garageos.core.enums.EstimateStatus;
import com.garageos.core.enums.EstimateType;
import com.garageos.core.enums.JobCardStatus;
import com.garageos.core.enums.RepairStatus;
import com.garageos.core.security.GarageScope;
import com.garageos.modules.catalog.service.CatalogService;
import com.garageos.modules.complaint.entity.Complaint;
import com.garageos.modules.complaint.repository.ComplaintRepository;
import com.garageos.modules.customer.repository.CustomerRepository;
import com.garageos.modules.estimate.entity.Estimate;
import com.garageos.modules.estimate.repository.EstimateRepository;
import com.garageos.modules.estimateitem.entity.EstimateItem;
import com.garageos.modules.estimateitem.mapper.EstimateItemMapperImpl;
import com.garageos.modules.estimateitem.repository.EstimateItemRepository;
import com.garageos.modules.estimateitem.service.impl.EstimateItemServiceImpl;
import com.garageos.modules.estimateitem.tax.EstimateTotalsCalculator;
import com.garageos.modules.jobcard.entity.JobCard;
import com.garageos.modules.repairtask.entity.RepairTask;
import com.garageos.modules.repairtask.repository.RepairTaskRepository;
import org.junit.jupiter.api.AfterEach;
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
import static org.mockito.Mockito.*;

/**
 * The customer's complaint-level decision on a supplementary estimate applies to that estimate only: lines and work
 * the approved original authorised are never touched (V97).
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class SupplementaryLineDecisionTest {

    @Mock private EstimateRepository estimateRepository;
    @Mock private EstimateItemRepository repository;
    @Mock private ComplaintRepository complaintRepository;
    @Mock private CustomerRepository customerRepository;
    @Mock private RepairTaskRepository repairTaskRepository;
    @Mock private CatalogService catalogService;
    @Mock private EstimateTotalsCalculator totalsCalculator;
    @Mock private GarageScope garageScope;

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void decliningAComplaintOnTheSupplementaryLeavesTheApprovedOriginalAndItsWorkAlone() {
        EstimateItemServiceImpl service = new EstimateItemServiceImpl(estimateRepository, repository,
                complaintRepository, new EstimateItemMapperImpl(), customerRepository, repairTaskRepository,
                catalogService, totalsCalculator, garageScope);

        JobCard job = jobCard(JobCardStatus.REPAIR_IN_PROGRESS);
        Complaint brakes = new Complaint();
        ReflectionTestUtils.setField(brakes, "id", 5L);
        Estimate original = estimate(1, job, EstimateType.ORIGINAL, EstimateStatus.APPROVED);
        Estimate supplementary = estimate(2, job, EstimateType.SUPPLEMENTARY, EstimateStatus.WAITING_FOR_APPROVAL);
        EstimateItem originalLine = item(11, original, true);
        originalLine.setComplaint(brakes);
        EstimateItem extraLine = item(21, supplementary, true);
        extraLine.setComplaint(brakes);

        RepairTask originalWork = RepairTask.builder().jobCard(job).complaint(brakes).estimateItem(originalLine)
                .status(RepairStatus.IN_PROGRESS).build();

        when(repository.findEstimateIdsByComplaintId(5L)).thenReturn(List.of(1L, 2L));
        when(estimateRepository.findAllById(List.of(1L, 2L))).thenReturn(List.of(original, supplementary));
        when(estimateRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(supplementary));
        when(repository.findByComplaintId(5L)).thenReturn(List.of(originalLine, extraLine));
        when(repository.saveAll(any())).thenAnswer(inv -> inv.getArgument(0));
        when(customerRepository.findByMobileNumber(CUSTOMER_MOBILE)).thenReturn(Optional.of(job.getCustomer()));
        when(repairTaskRepository.findAllByJobCardIdAndComplaintId(10L, 5L)).thenReturn(List.of(originalWork));
        actAs(60, "CUSTOMER");

        var result = service.setComplaintItemsSelection(5L, false);

        assertThat(result).extracting("id").containsExactly(21L);
        assertThat(extraLine.getSelected()).isFalse();
        assertThat(originalLine.getSelected()).isTrue();
        assertThat(originalWork.getStatus()).isEqualTo(RepairStatus.IN_PROGRESS);
        verify(totalsCalculator).recalculate(supplementary);
        verify(totalsCalculator, never()).recalculate(original);
    }

    @Test
    void aSupersededVersionCanNoLongerBeReDecided() {
        EstimateItemServiceImpl service = new EstimateItemServiceImpl(estimateRepository, repository,
                complaintRepository, new EstimateItemMapperImpl(), customerRepository, repairTaskRepository,
                catalogService, totalsCalculator, garageScope);
        JobCard job = jobCard(JobCardStatus.ESTIMATE_PENDING);
        Estimate old = estimate(1, job, EstimateType.ORIGINAL, EstimateStatus.SUPERSEDED);
        EstimateItem line = item(11, old, true);
        when(repository.findEstimateIdById(11L)).thenReturn(Optional.of(1L));
        when(estimateRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(old));
        when(repository.findById(11L)).thenReturn(Optional.of(line));
        when(customerRepository.findByMobileNumber(CUSTOMER_MOBILE)).thenReturn(Optional.of(job.getCustomer()));
        actAs(60, "CUSTOMER");

        assertThatThrownBy(() -> service.setItemSelection(11L, false))
                .hasMessageContaining("replaced by a newer revision");
        assertThat(line.getSelected()).isTrue();
    }
}
