package com.garageos.modules.estimate.mapper;

import com.garageos.core.enums.EstimateStatus;
import com.garageos.core.enums.EstimateType;
import com.garageos.core.enums.InvoiceStatus;
import com.garageos.core.enums.PaymentStatus;
import com.garageos.modules.estimate.dto.response.EstimateResponse;
import com.garageos.modules.estimate.entity.Estimate;
import com.garageos.modules.invoice.dto.response.InvoiceResponse;
import com.garageos.modules.invoice.entity.Invoice;
import com.garageos.modules.invoice.mapper.InvoiceMapperImpl;
import com.garageos.modules.jobcard.entity.JobCard;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Job history timeline (2026-12-17): estimate and invoice versions carry the persisted time they were created /
 * issued, so the app never has to guess (or use download time for) when they happened. Additive fields only.
 */
class HistoryTimestampsMapperTest {

    @Test
    void anEstimateResponseCarriesItsPersistedCreationTime() {

        JobCard jobCard = new JobCard();
        jobCard.setId(5L);

        Estimate estimate = new Estimate();
        estimate.setId(41L);
        estimate.setEstimateNumber("G001-EST-2026-000004");
        estimate.setJobCard(jobCard);
        estimate.setStatus(EstimateStatus.WAITING_FOR_APPROVAL);
        estimate.setEstimateType(EstimateType.SUPPLEMENTARY);
        estimate.setRevisionNumber(1);
        estimate.setGrandTotal(new BigDecimal("826.00"));
        LocalDateTime created = LocalDateTime.of(2026, 12, 17, 9, 24, 40);
        estimate.setCreatedAt(created);

        EstimateResponse response = new EstimateMapperImpl().toResponse(estimate);

        assertThat(response.getCreatedAt()).isEqualTo(created);
        assertThat(response.getEstimateType()).isEqualTo("SUPPLEMENTARY");
    }

    @Test
    void anEstimateWithoutACreationTimeStaysNullRatherThanInvented() {

        Estimate estimate = new Estimate();
        estimate.setId(1L);
        estimate.setStatus(EstimateStatus.DRAFT);

        assertThat(new EstimateMapperImpl().toResponse(estimate).getCreatedAt()).isNull();
    }

    @Test
    void anInvoiceResponseCarriesItsIssueTimeNextToTheCancellationTime() {

        Invoice invoice = new Invoice();
        invoice.setId(90L);
        invoice.setInvoiceNumber("INV-90");
        invoice.setInvoiceStatus(InvoiceStatus.CANCELLED);
        invoice.setPaymentStatus(PaymentStatus.PENDING);
        invoice.setVersionNumber(1);
        LocalDateTime issued = LocalDateTime.of(2026, 12, 17, 8, 0, 0);
        LocalDateTime cancelled = LocalDateTime.of(2026, 12, 17, 20, 0, 0);
        invoice.setGeneratedAt(issued);
        invoice.setCancelledAt(cancelled);

        InvoiceResponse response = new InvoiceMapperImpl().toResponse(invoice);

        assertThat(response.getGeneratedAt()).isEqualTo(issued);
        assertThat(response.getCancelledAt()).isEqualTo(cancelled);
    }
}
