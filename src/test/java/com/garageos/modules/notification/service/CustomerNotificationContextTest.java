package com.garageos.modules.notification.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.garageos.core.enums.EstimateType;
import com.garageos.core.enums.QualityCheckStatus;
import com.garageos.modules.estimate.entity.Estimate;
import com.garageos.modules.estimate.repository.EstimateRepository;
import com.garageos.modules.invoice.entity.Invoice;
import com.garageos.modules.invoice.repository.InvoiceRepository;
import com.garageos.modules.qualitycheck.entity.QualityCheckAttempt;
import com.garageos.modules.qualitycheck.repository.QualityCheckAttemptRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class CustomerNotificationContextTest {

    private final EstimateRepository estimates = mock(EstimateRepository.class);
    private final InvoiceRepository invoices = mock(InvoiceRepository.class);
    private final QualityCheckAttemptRepository attempts = mock(QualityCheckAttemptRepository.class);
    private final CustomerNotificationContext context = new CustomerNotificationContext(estimates, invoices, attempts);

    @Test
    void supplementaryEstimate() {
        Estimate extra = new Estimate();
        extra.setEstimateType(EstimateType.SUPPLEMENTARY);
        Estimate original = new Estimate();
        when(estimates.findById(13L)).thenReturn(Optional.of(extra));
        when(estimates.findById(10L)).thenReturn(Optional.of(original));

        assertThat(context.isSupplementaryEstimate(13L)).isTrue();
        assertThat(context.isSupplementaryEstimate(10L)).isFalse();
        assertThat(context.isSupplementaryEstimate(99L)).isFalse();
        assertThat(context.isSupplementaryEstimate(null)).isFalse();
    }

    @Test
    void replacementInvoice_isVersionTwoOrLater() {
        Invoice v1 = new Invoice();
        Invoice v2 = new Invoice();
        v2.setVersionNumber(2);
        v2.setReplacesInvoiceId(50L);
        when(invoices.findById(50L)).thenReturn(Optional.of(v1));
        when(invoices.findById(51L)).thenReturn(Optional.of(v2));

        assertThat(context.isReplacementInvoice(51L)).isTrue();
        assertThat(context.isReplacementInvoice(50L)).isFalse();
        assertThat(context.isReplacementInvoice(77L)).isFalse();
    }

    @Test
    void rework_whenTheLatestAttemptFailed() {
        when(attempts.findByJobCardIdOrderByAttemptNumberAsc(1L)).thenReturn(List.of(attempt(1, QualityCheckStatus.FAILED)));
        when(attempts.findByJobCardIdOrderByAttemptNumberAsc(2L)).thenReturn(
                List.of(attempt(1, QualityCheckStatus.FAILED), attempt(2, QualityCheckStatus.PASSED)));

        assertThat(context.isReworkAfterFailedQualityCheck(1L)).isTrue();
        assertThat(context.isReworkAfterFailedQualityCheck(2L)).isFalse();
        assertThat(context.isReworkAfterFailedQualityCheck(3L)).isFalse();
        assertThat(context.isReworkAfterFailedQualityCheck(null)).isFalse();
    }

    private static QualityCheckAttempt attempt(int n, QualityCheckStatus result) {
        QualityCheckAttempt a = new QualityCheckAttempt();
        a.setAttemptNumber(n);
        a.setResult(result);
        return a;
    }
}
