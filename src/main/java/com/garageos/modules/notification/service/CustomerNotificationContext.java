package com.garageos.modules.notification.service;

import com.garageos.core.enums.QualityCheckStatus;
import com.garageos.modules.estimate.entity.Estimate;
import com.garageos.modules.estimate.repository.EstimateRepository;
import com.garageos.modules.invoice.repository.InvoiceRepository;
import com.garageos.modules.qualitycheck.entity.QualityCheckAttempt;
import com.garageos.modules.qualitycheck.repository.QualityCheckAttemptRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Read-only lookups that let {@link NotificationTemplateFactory} give the CUSTOMER the rework wording of
 * docs/plans/ui-chat-notifications-history-estimate.md section 4D ("Additional approval required", "Final quality
 * check", "Updated invoice available") for the same event types staff already receive unchanged.
 *
 * Every method answers a yes/no about the event's own record and fails closed (false) when the record is missing;
 * nothing from the record (amounts, remarks, names, reasons) ever reaches the notification text.
 */
@Component
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CustomerNotificationContext {

    private final EstimateRepository estimateRepository;
    private final InvoiceRepository invoiceRepository;
    private final QualityCheckAttemptRepository qualityCheckAttemptRepository;

    /** The estimate is a SUPPLEMENTARY (additional work) estimate. */
    public boolean isSupplementaryEstimate(Long estimateId) {
        return estimateId != null
                && estimateRepository.findById(estimateId).map(Estimate::isSupplementary).orElse(false);
    }

    /** The invoice replaces a cancelled one: version 2 or later (V99). */
    public boolean isReplacementInvoice(Long invoiceId) {
        return invoiceId != null
                && invoiceRepository.findById(invoiceId)
                .map(i -> i.getReplacesInvoiceId() != null
                        || (i.getVersionNumber() != null && i.getVersionNumber() > 1))
                .orElse(false);
    }

    /** The job's latest decided quality-check attempt failed, i.e. the repair just finished is rework. */
    public boolean isReworkAfterFailedQualityCheck(Long jobCardId) {
        if (jobCardId == null) {
            return false;
        }
        List<QualityCheckAttempt> attempts = qualityCheckAttemptRepository.findByJobCardIdOrderByAttemptNumberAsc(jobCardId);
        return !attempts.isEmpty() && attempts.get(attempts.size() - 1).getResult() == QualityCheckStatus.FAILED;
    }
}
