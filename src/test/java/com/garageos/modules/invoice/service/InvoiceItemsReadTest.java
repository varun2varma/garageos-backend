package com.garageos.modules.invoice.service;

import com.garageos.core.enums.EstimateItemType;
import com.garageos.core.enums.EstimateStatus;
import com.garageos.core.enums.EstimateType;
import com.garageos.core.enums.InvoiceStatus;
import com.garageos.core.enums.JobCardStatus;
import com.garageos.core.exception.ResourceNotFoundException;
import com.garageos.modules.customer.repository.CustomerRepository;
import com.garageos.modules.estimate.entity.Estimate;
import com.garageos.modules.estimate.repository.EstimateRepository;
import com.garageos.modules.estimateitem.repository.EstimateItemRepository;
import com.garageos.modules.identity.security.principal.GarageUserPrincipal;
import com.garageos.modules.invoice.entity.Invoice;
import com.garageos.modules.invoice.mapper.InvoiceMapperImpl;
import com.garageos.modules.invoice.repository.InvoiceRepository;
import com.garageos.modules.invoice.service.impl.InvoiceServiceImpl;
import com.garageos.modules.invoiceitem.dto.response.InvoiceItemResponse;
import com.garageos.modules.invoiceitem.entity.InvoiceItem;
import com.garageos.modules.invoiceitem.mapper.InvoiceItemMapperImpl;
import com.garageos.modules.invoiceitem.repository.InvoiceItemRepository;
import com.garageos.modules.jobcard.entity.JobCard;
import com.garageos.modules.jobcard.repository.JobCardRepository;
import com.garageos.modules.jobcard.service.JobCardService;
import com.garageos.modules.jobcard.validator.JobCardStatusValidator;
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

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static com.garageos.support.RevisionTestData.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;

/** GET /invoices/{id}/items: the issued line snapshot, behind the same access rule as GET /invoices/{id}. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class InvoiceItemsReadTest {

    @Mock private InvoiceRepository invoiceRepository;
    @Mock private EstimateRepository estimateRepository;
    @Mock private JobCardRepository jobCardRepository;
    @Mock private InvoiceItemRepository invoiceItemRepository;
    @Mock private EstimateItemRepository estimateItemRepository;
    @Mock private JobCardService jobCardService;
    @Mock private CustomerRepository customerRepository;

    private InvoiceServiceImpl service;
    private Invoice invoice;

    @BeforeEach
    void setUp() {
        service = new InvoiceServiceImpl(invoiceRepository, estimateRepository, new InvoiceMapperImpl(),
                jobCardRepository, invoiceItemRepository, estimateItemRepository, new JobCardStatusValidator(),
                jobCardService, customerRepository);
        ReflectionTestUtils.setField(service, "invoiceItemMapper", new InvoiceItemMapperImpl());

        JobCard job = jobCard(JobCardStatus.INVOICE_GENERATED);
        Estimate original = estimate(1, job, EstimateType.ORIGINAL, EstimateStatus.APPROVED);

        invoice = new Invoice();
        ReflectionTestUtils.setField(invoice, "id", 900L);
        invoice.setEstimate(original);
        invoice.setInvoiceStatus(InvoiceStatus.GENERATED);

        when(invoiceRepository.findById(900L)).thenReturn(Optional.of(invoice));
        when(invoiceRepository.findById(anyLong())).thenAnswer(inv ->
                Long.valueOf(900L).equals(inv.getArgument(0)) ? Optional.of(invoice) : Optional.empty());
        // Out of order on purpose: the service returns them by id.
        when(invoiceItemRepository.findByInvoiceId(900L)).thenReturn(List.of(
                line(32, "Supplementary: wiper blade", "700.00"),
                line(31, "Brake pads", "4800.00")));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private InvoiceItem line(long id, String description, String total) {
        InvoiceItem item = new InvoiceItem();
        ReflectionTestUtils.setField(item, "id", id);
        item.setInvoice(invoice);
        item.setItemType(EstimateItemType.LABOUR);
        item.setDescription(description);
        item.setQuantity(BigDecimal.ONE);
        item.setUnitPrice(new BigDecimal(total));
        item.setTotalPrice(new BigDecimal(total));
        item.setTaxableValue(new BigDecimal(total));
        item.setLineTotal(new BigDecimal(total));
        item.setGstRatePercent(new BigDecimal("18.00"));
        return item;
    }

    @Test
    void ownGarageStaffGetTheSnapshotLinesInOrder() {
        actAs(7, "MANAGER");

        List<InvoiceItemResponse> items = service.getInvoiceItems(900L);

        assertThat(items).extracting(InvoiceItemResponse::getId).containsExactly(31L, 32L);
        assertThat(items).extracting(InvoiceItemResponse::getInvoiceId).containsOnly(900L);
        assertThat(items.get(1).getDescription()).isEqualTo("Supplementary: wiper blade");
        assertThat(items.get(1).getLineTotal()).isEqualByComparingTo("700.00");
        assertThat(items.get(0).getGstRatePercent()).isEqualByComparingTo("18.00");
    }

    @Test
    void theJobCardsOwnCustomerMayReadTheLines() {
        actAs(60, "CUSTOMER");
        when(customerRepository.findByMobileNumber(CUSTOMER_MOBILE)).thenReturn(Optional.of(customer()));

        assertThat(service.getInvoiceItems(900L)).hasSize(2);
    }

    @Test
    void staffOfAnotherGarageGetNotFoundAndNoLinesAreRead() {
        GarageUserPrincipal stranger = new GarageUserPrincipal(8L, 99L, "u8", "x", "Other", "Garage", null,
                "9222222222", false, null, Set.of("MANAGER"), Set.of(), List.of());
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(stranger, null, List.of()));

        assertThatThrownBy(() -> service.getInvoiceItems(900L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Invoice not found");
        verify(invoiceItemRepository, never()).findByInvoiceId(anyLong());
    }

    @Test
    void anUnknownInvoiceIsNotFound() {
        actAs(7, "MANAGER");

        assertThatThrownBy(() -> service.getInvoiceItems(1234L)).isInstanceOf(ResourceNotFoundException.class);
    }
}
