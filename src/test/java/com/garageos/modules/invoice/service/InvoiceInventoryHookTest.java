package com.garageos.modules.invoice.service;

import com.garageos.core.enums.EstimateStatus;
import com.garageos.core.enums.InvoiceStatus;
import com.garageos.core.enums.JobCardStatus;
import com.garageos.core.enums.PaymentStatus;
import com.garageos.core.enums.identity.UserStatus;
import com.garageos.core.exception.BusinessException;
import com.garageos.modules.customer.repository.CustomerRepository;
import com.garageos.modules.estimate.entity.Estimate;
import com.garageos.modules.estimate.repository.EstimateRepository;
import com.garageos.modules.estimateitem.repository.EstimateItemRepository;
import com.garageos.modules.garage.entity.Garage;
import com.garageos.modules.identity.security.principal.GarageUserPrincipal;
import com.garageos.modules.inventory.service.InventoryJobUsageService;
import com.garageos.modules.invoice.entity.Invoice;
import com.garageos.modules.invoice.mapper.InvoiceMapper;
import com.garageos.modules.invoice.repository.InvoiceRepository;
import com.garageos.modules.invoice.service.impl.InvoiceServiceImpl;
import com.garageos.modules.invoiceitem.repository.InvoiceItemRepository;
import com.garageos.modules.jobcard.entity.JobCard;
import com.garageos.modules.jobcard.repository.JobCardRepository;
import com.garageos.modules.jobcard.service.JobCardService;
import com.garageos.modules.jobcard.validator.JobCardStatusValidator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;

/** The inventory hooks in invoice generation / cancellation: called with the job card and the invoice id. */
class InvoiceInventoryHookTest {

    private final InvoiceRepository invoiceRepository = mock(InvoiceRepository.class);
    private final EstimateRepository estimateRepository = mock(EstimateRepository.class);
    private final InvoiceMapper invoiceMapper = mock(InvoiceMapper.class);
    private final JobCardRepository jobCardRepository = mock(JobCardRepository.class);
    private final InvoiceItemRepository invoiceItemRepository = mock(InvoiceItemRepository.class);
    private final EstimateItemRepository estimateItemRepository = mock(EstimateItemRepository.class);
    private final JobCardStatusValidator validator = mock(JobCardStatusValidator.class);
    private final InventoryJobUsageService inventory = mock(InventoryJobUsageService.class);

    private InvoiceServiceImpl service;
    private JobCard jobCard;
    private Estimate estimate;

    @BeforeEach
    void setUp() {
        service = new InvoiceServiceImpl(invoiceRepository, estimateRepository, invoiceMapper, jobCardRepository,
                invoiceItemRepository, estimateItemRepository, validator, mock(JobCardService.class),
                mock(CustomerRepository.class));
        ReflectionTestUtils.setField(service, "inventoryJobUsageService", inventory);

        Garage garage = new Garage();
        garage.setId(10L);
        garage.setGarageCode("GRG01");

        jobCard = new JobCard();
        jobCard.setId(100L);
        jobCard.setGarage(garage);
        jobCard.setJobCardNumber("JC-100");
        jobCard.setStatus(JobCardStatus.REPAIR_COMPLETED);

        estimate = new Estimate();
        estimate.setId(50L);
        estimate.setJobCard(jobCard);
        estimate.setStatus(EstimateStatus.APPROVED);

        GarageUserPrincipal principal = new GarageUserPrincipal(1L, 10L, "m", "x", "M", null, null, "9",
                false, UserStatus.ACTIVE, Set.of("MANAGER"), Set.of(), List.of());
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, List.of()));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void generatingAnInvoiceConsumesTheJobsInProgressPartsForThatInvoice() {

        when(jobCardRepository.findByJobCardNumber("JC-100")).thenReturn(Optional.of(jobCard));
        when(estimateRepository.findByJobCardId(100L)).thenReturn(Optional.of(estimate));
        when(estimateRepository.findByIdForUpdate(50L)).thenReturn(Optional.of(estimate));
        when(estimateRepository.findStatusById(50L)).thenReturn(Optional.of(EstimateStatus.APPROVED));
        when(invoiceRepository.existsByEstimateId(50L)).thenReturn(false);
        when(invoiceRepository.findTopByEstimateJobCardGarageIdOrderByIdDesc(anyLong())).thenReturn(Optional.empty());
        when(estimateItemRepository.findByEstimateId(50L)).thenReturn(List.of());
        when(invoiceRepository.save(any(Invoice.class))).thenAnswer(i -> {
            Invoice inv = i.getArgument(0);
            inv.setId(900L);
            return inv;
        });

        service.generateInvoice("JC-100");

        verify(inventory).consumeForInvoice(100L, 900L);
        verify(inventory, never()).revertForInvoice(any(), any());
    }

    @Test
    void cancellingAnUnpaidInvoiceRevertsExactlyThatInvoicesConsumption() {

        Invoice invoice = new Invoice();
        invoice.setId(900L);
        invoice.setEstimate(estimate);
        invoice.setInvoiceStatus(InvoiceStatus.GENERATED);
        invoice.setPaymentStatus(PaymentStatus.PENDING);
        when(invoiceRepository.findById(900L)).thenReturn(Optional.of(invoice));

        service.deleteInvoice(900L);

        verify(inventory).revertForInvoice(100L, 900L);
    }

    @Test
    void aRefusedCancellationLeavesInventoryAlone() {

        Invoice invoice = new Invoice();
        invoice.setId(900L);
        invoice.setEstimate(estimate);
        invoice.setInvoiceStatus(InvoiceStatus.CANCELLED);
        when(invoiceRepository.findById(900L)).thenReturn(Optional.of(invoice));

        assertThatThrownBy(() -> service.deleteInvoice(900L)).isInstanceOf(BusinessException.class);

        verifyNoInteractions(inventory);
    }
}
