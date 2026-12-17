package com.garageos.modules.notification.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.garageos.core.enums.notification.NotificationEventType;
import com.garageos.modules.notification.event.NotificationFacts;
import com.garageos.modules.notification.service.NotificationTemplateFactory.Rendered;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Customer wording for rework events (spec section 4D) goes to the CUSTOMER persona only; staff, owner and
 * technicians keep their existing text; an ordinary (non-rework) event keeps the customer's existing text.
 */
class NotificationTemplateFactoryCustomerReworkTest {

    private final CustomerNotificationContext context = mock(CustomerNotificationContext.class);
    private NotificationTemplateFactory factory;

    @BeforeEach
    void setUp() {
        factory = new NotificationTemplateFactory(context);
    }

    /** Facts as the worker sees them: JSON numbers come back as Integer. */
    private static Map<String, Object> facts(int entityId, int jobCardId) {
        Map<String, Object> facts = new HashMap<>();
        facts.put(NotificationFacts.JOB_CARD_NUMBER, "G001-JC-2026-000002");
        facts.put(NotificationFacts.ENTITY_ID, entityId);
        facts.put(NotificationFacts.JOB_CARD_ID, jobCardId);
        return facts;
    }

    @Test
    void supplementaryEstimateSent_customerSeesAdditionalApprovalRequired() {
        when(context.isSupplementaryEstimate(13L)).thenReturn(true);

        Rendered r = factory.render(NotificationEventType.ESTIMATE_READY_FOR_APPROVAL,
                NotificationPersona.CUSTOMER, facts(13, 100));

        assertThat(r.title()).isEqualTo("Additional approval required");
        assertThat(r.message()).isEqualTo(
                "Please review the additional work identified during your vehicle's repair (G001-JC-2026-000002).");
    }

    @Test
    void ordinaryEstimateSent_keepsTheExistingCustomerText() {
        when(context.isSupplementaryEstimate(10L)).thenReturn(false);

        Rendered r = factory.render(NotificationEventType.ESTIMATE_READY_FOR_APPROVAL,
                NotificationPersona.CUSTOMER, facts(10, 100));

        assertThat(r.title()).isEqualTo("Your estimate is ready");
    }

    @Test
    void supplementaryApproved_customerVsStaff() {
        when(context.isSupplementaryEstimate(13L)).thenReturn(true);

        Rendered customer = factory.render(NotificationEventType.ESTIMATE_APPROVED,
                NotificationPersona.CUSTOMER, facts(13, 100));
        Rendered staff = factory.render(NotificationEventType.ESTIMATE_APPROVED,
                NotificationPersona.STAFF, facts(13, 100));

        assertThat(customer.title()).isEqualTo("Additional work approved");
        assertThat(customer.message()).isEqualTo("Your approval has been recorded (G001-JC-2026-000002). "
                + "The team can proceed with the approved additional work.");
        assertThat(staff.title()).isEqualTo("Estimate approved");
        assertThat(staff.message()).isEqualTo("The estimate has been approved (G001-JC-2026-000002).");
    }

    @Test
    void supplementaryDeclined_customerWording() {
        when(context.isSupplementaryEstimate(13L)).thenReturn(true);

        Rendered r = factory.render(NotificationEventType.ESTIMATE_REJECTED,
                NotificationPersona.CUSTOMER, facts(13, 100));

        assertThat(r.title()).isEqualTo("Additional work declined");
        assertThat(r.message()).endsWith("The team will continue with the authorised work where possible.");
    }

    @Test
    void reworkCompleted_customerSeesFinalQualityCheck_firstRepairKeepsRepairCompleted() {
        when(context.isReworkAfterFailedQualityCheck(100L)).thenReturn(true);
        when(context.isReworkAfterFailedQualityCheck(101L)).thenReturn(false);

        Rendered rework = factory.render(NotificationEventType.JOB_REPAIR_COMPLETED,
                NotificationPersona.CUSTOMER, facts(100, 100));
        Rendered first = factory.render(NotificationEventType.JOB_REPAIR_COMPLETED,
                NotificationPersona.CUSTOMER, facts(101, 101));
        Rendered staff = factory.render(NotificationEventType.JOB_REPAIR_COMPLETED,
                NotificationPersona.STAFF, facts(100, 100));

        assertThat(rework.title()).isEqualTo("Final quality check");
        assertThat(rework.message()).isEqualTo(
                "The additional work is complete and your vehicle is undergoing another check (G001-JC-2026-000002).");
        assertThat(first.title()).isEqualTo("Repair completed");
        assertThat(staff.title()).isEqualTo("Repair completed");
        assertThat(staff.message()).isEqualTo("Repair completed (G001-JC-2026-000002).");
    }

    @Test
    void qualityCheckEvents_neverSayFailedToACustomer_staffWordingUnchanged() {
        Rendered customerFailed = factory.render(NotificationEventType.QUALITY_CHECK_FAILED,
                NotificationPersona.CUSTOMER, facts(100, 100));
        Rendered customerPassed = factory.render(NotificationEventType.QUALITY_CHECK_PASSED,
                NotificationPersona.CUSTOMER, facts(100, 100));
        Rendered technician = factory.render(NotificationEventType.QUALITY_CHECK_FAILED,
                NotificationPersona.TECHNICIAN, facts(100, 100));
        Rendered staff = factory.render(NotificationEventType.QUALITY_CHECK_FAILED,
                NotificationPersona.STAFF, facts(100, 100));

        assertThat(customerFailed.title()).isEqualTo("Additional quality work in progress");
        assertThat(customerFailed.message())
                .isEqualTo("Our team is addressing an item identified during the quality check (G001-JC-2026-000002).");
        assertThat(customerFailed.title() + customerFailed.message()).doesNotContainIgnoringCase("fail");
        assertThat(customerPassed.title()).isEqualTo("Quality check completed");
        assertThat(technician.title()).isEqualTo("Quality check failed — rework required");
        assertThat(staff.title()).isEqualTo("Quality check failed");
    }

    @Test
    void replacementInvoice_customerSeesUpdatedInvoiceAvailable_firstInvoiceAndStaffUnchanged() {
        when(context.isReplacementInvoice(51L)).thenReturn(true);
        when(context.isReplacementInvoice(50L)).thenReturn(false);

        Rendered replacement = factory.render(NotificationEventType.INVOICE_GENERATED,
                NotificationPersona.CUSTOMER, facts(51, 100));
        Rendered first = factory.render(NotificationEventType.INVOICE_GENERATED,
                NotificationPersona.CUSTOMER, facts(50, 100));
        Rendered owner = factory.render(NotificationEventType.INVOICE_GENERATED,
                NotificationPersona.OWNER, facts(51, 100));

        assertThat(replacement.title()).isEqualTo("Updated invoice available");
        assertThat(replacement.message()).isEqualTo("The previous invoice has been cancelled and replaced "
                + "(G001-JC-2026-000002). Please review the current invoice.");
        assertThat(first.title()).isEqualTo("Your invoice is ready");
        assertThat(owner.title()).isEqualTo("Invoice generated");
    }

    @Test
    void withoutContext_orWithoutIds_theFactoryFallsBackToThePlainCustomerText() {
        NotificationTemplateFactory plain = new NotificationTemplateFactory();
        Map<String, Object> noIds = Map.of(NotificationFacts.JOB_CARD_NUMBER, "G001-JC-2026-000002");

        assertThat(plain.render(NotificationEventType.INVOICE_GENERATED, NotificationPersona.CUSTOMER, facts(51, 100))
                .title()).isEqualTo("Your invoice is ready");
        assertThat(factory.render(NotificationEventType.ESTIMATE_READY_FOR_APPROVAL, NotificationPersona.CUSTOMER, noIds)
                .title()).isEqualTo("Your estimate is ready");
    }
}
