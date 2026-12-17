package com.garageos.modules.inspectionfinding.service.impl;

import com.garageos.modules.garage.entity.Garage;
import com.garageos.modules.identity.security.principal.GarageUserPrincipal;
import com.garageos.modules.inspectionfinding.repository.InspectionFindingRepository;
import com.garageos.modules.inspectionmaster.repository.InspectionMasterItemRepository;
import com.garageos.modules.inspectionmaster.repository.InspectionMasterRepository;
import com.garageos.modules.jobcard.entity.JobCard;
import com.garageos.modules.jobcard.repository.JobCardRepository;
import com.garageos.modules.vehicle.entity.Vehicle;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Regression: a vehicle with no matching inspection master (for example one added manually, not from the vehicle
 * master) used to make "start inspection" fail with "Inspection Master not found.", rolling back the whole start and
 * leaving the job card stuck in OPEN. Starting must now succeed with an empty checklist.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class InspectionTemplateFallbackTest {

    @Mock private InspectionFindingRepository repository;
    @Mock private JobCardRepository jobCardRepository;
    @Mock private InspectionMasterRepository inspectionMasterRepository;
    @Mock private InspectionMasterItemRepository inspectionMasterItemRepository;

    private InspectionFindingServiceImpl service;
    private JobCard jobCard;

    @BeforeEach
    void setUp() {
        service = new InspectionFindingServiceImpl(repository, null, jobCardRepository, inspectionMasterRepository,
                inspectionMasterItemRepository, null, null);

        Garage garage = new Garage();
        ReflectionTestUtils.setField(garage, "id", 4L);
        Vehicle vehicle = new Vehicle();
        vehicle.setBrand("Hindustan Motors");
        vehicle.setModel("Ambassador Classic");
        jobCard = new JobCard();
        ReflectionTestUtils.setField(jobCard, "id", 10L);
        jobCard.setGarage(garage);
        jobCard.setVehicle(vehicle);
        jobCard.setOdometerReading(120_000L);
        when(jobCardRepository.findById(10L)).thenReturn(Optional.of(jobCard));

        GarageUserPrincipal staff = mock(GarageUserPrincipal.class);
        when(staff.getGarageId()).thenReturn(4L);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(staff, null, List.of()));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void aVehicleWithNoMatchingMasterStartsWithAnEmptyChecklistInsteadOfFailing() {
        when(inspectionMasterRepository.findApplicableInspectionMaster(any(), any(), any(), any(), any(), anyInt()))
                .thenReturn(Optional.empty());

        boolean loaded = service.loadInspectionTemplateIfAvailable(10L);

        assertThat(loaded).isFalse();
        verify(repository, never()).saveAll(anyList());
    }

    @Test
    void aJobWithoutAnOdometerReadingAlsoStartsWithAnEmptyChecklist() {
        jobCard.setOdometerReading(null);

        assertThat(service.loadInspectionTemplateIfAvailable(10L)).isFalse();
        verify(inspectionMasterRepository, never())
                .findApplicableInspectionMaster(any(), any(), any(), any(), any(), any());
    }

    @Test
    void anAlreadyLoadedChecklistIsLeftAsItIs() {
        when(repository.existsByJobCardId(10L)).thenReturn(true);

        assertThat(service.loadInspectionTemplateIfAvailable(10L)).isTrue();
        verify(repository, never()).saveAll(anyList());
    }
}
