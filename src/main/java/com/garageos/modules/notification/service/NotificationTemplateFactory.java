package com.garageos.modules.notification.service;

import com.garageos.core.enums.notification.NotificationEventType;
import com.garageos.modules.notification.event.NotificationFacts;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * Renders persona-appropriate title/message text. Text only ever contains
 * the job card number as a reference - no customer, vehicle, amount or
 * contact data - because it is shown on lock screens.
 *
 * Customer rework wording (docs/plans/ui-chat-notifications-history-estimate.md
 * section 4D): for the CUSTOMER persona only, additional-work estimates,
 * rework completion and replacement invoices get the customer copy instead
 * of the generic text, and quality-check events never say "failed" to a
 * customer. Staff wording is unchanged.
 */
@Component
public class NotificationTemplateFactory {

    public record Rendered(String title, String message) {
    }

    /** Record lookups for the customer rework wording; null means "plain wording" (e.g. hand-built tests). */
    private final CustomerNotificationContext customerContext;

    public NotificationTemplateFactory() {
        this(null);
    }

    @Autowired
    public NotificationTemplateFactory(CustomerNotificationContext customerContext) {
        this.customerContext = customerContext;
    }

    public Rendered render(NotificationEventType type, NotificationPersona persona, Map<String, Object> facts) {

        Object number = facts == null ? null : facts.get(NotificationFacts.JOB_CARD_NUMBER);
        String ref = number == null ? "" : " (" + number + ")";
        boolean customer = persona == NotificationPersona.CUSTOMER;
        boolean owner = persona == NotificationPersona.OWNER;
        boolean driver = persona == NotificationPersona.DRIVER;
        boolean technician = persona == NotificationPersona.TECHNICIAN;

        Rendered customerRework = customer ? customerReworkWording(type, facts, ref) : null;
        if (customerRework != null) {
            return customerRework;
        }

        return switch (type) {

            case BOOKING_REQUESTED -> new Rendered(
                    owner ? "New booking received" : "New booking request",
                    "A customer has requested a service booking.");
            case BOOKING_CREATED_BY_STAFF -> new Rendered(
                    "Booking created",
                    "A service booking has been created for you.");
            case BOOKING_CONFIRMED -> new Rendered(
                    "Booking confirmed",
                    "Your service booking has been confirmed.");
            case BOOKING_REJECTED -> new Rendered(
                    "Booking not accepted",
                    "Your service booking could not be accepted. Open the app for details.");
            case EMERGENCY_REQUESTED -> new Rendered(
                    "Emergency assistance requested",
                    "A customer needs roadside help. Open the app to review and respond.");
            case BOOKING_CANCELLED -> new Rendered(
                    "Booking cancelled",
                    customer ? "Your service booking has been cancelled." : "A service booking has been cancelled.");

            case PICKUP_DRIVER_ASSIGNED -> driver
                    ? new Rendered("Pickup assigned", "You have been assigned a new vehicle trip.")
                    : new Rendered("Driver assigned", "A driver has been assigned to your vehicle trip.");
            case TRIP_ACCEPTED -> new Rendered(
                    "Trip accepted",
                    customer ? "Your driver has accepted the trip." : "The driver has accepted the trip.");
            case TRIP_STARTED -> new Rendered(
                    customer ? "Your driver is on the way" : "Trip started",
                    customer ? "Track your vehicle trip live in the app." : "A vehicle trip is now in progress.");
            case DRIVER_ARRIVED -> new Rendered(
                    "Your driver has arrived",
                    "Open the app to complete the vehicle handover.");
            case HANDOVER_CODE_GENERATED -> new Rendered(
                    "Customer handover required",
                    "The customer is ready to hand over. Verify the handover code in the app.");
            case HANDOVER_VERIFIED -> new Rendered(
                    "Handover verified",
                    "The vehicle handover has been verified.");
            case TRIP_COMPLETED -> new Rendered(
                    "Trip completed",
                    customer ? "Your vehicle trip has been completed." : "A vehicle trip has been completed.");

            case JOB_CARD_CREATED -> new Rendered(
                    customer ? "Service started" : "New job card",
                    customer
                            ? "A job card has been opened for your vehicle" + ref + "."
                            : "A job card has been created" + ref + ".");

            case INSPECTION_STARTED -> new Rendered(
                    "Inspection started",
                    "Inspection of your vehicle has started" + ref + ".");
            case INSPECTION_COMPLETED -> new Rendered(
                    "Inspection completed",
                    customer
                            ? "Inspection of your vehicle is complete" + ref + "."
                            : "Inspection completed" + ref + ".");

            case ESTIMATE_READY_FOR_APPROVAL -> new Rendered(
                    "Your estimate is ready",
                    "Please review and approve your estimate" + ref + ".");
            case ESTIMATE_APPROVED -> new Rendered(
                    customer ? "Estimate approved" : "Estimate approved",
                    customer
                            ? "Your estimate has been approved" + ref + "."
                            : "The estimate has been approved" + ref + ".");
            case ESTIMATE_REJECTED -> new Rendered(
                    "Estimate rejected",
                    "The estimate was rejected" + ref + ".");

            case REPAIR_TASK_ASSIGNED -> new Rendered(
                    "New repair task assigned",
                    "A repair task has been assigned to you" + ref + ".");
            case REPAIR_TASK_STARTED -> new Rendered(
                    "Repair task started",
                    "A repair task has been started" + ref + ".");
            case REPAIR_TASK_COMPLETED -> new Rendered(
                    "Repair task completed",
                    "A repair task has been completed" + ref + ".");

            case JOB_REPAIR_STARTED -> new Rendered(
                    "Repair started",
                    "Repair of your vehicle has started" + ref + ".");
            case JOB_REPAIR_COMPLETED -> new Rendered(
                    "Repair completed",
                    customer
                            ? "Repair of your vehicle is complete" + ref + "."
                            : "Repair completed" + ref + ".");

            case QUALITY_CHECK_STARTED -> new Rendered(
                    "Quality check started",
                    "Quality check has started" + ref + ".");
            case QUALITY_CHECK_PASSED -> new Rendered(
                    "Quality check passed",
                    "Quality check passed" + ref + ".");
            case QUALITY_CHECK_FAILED -> new Rendered(
                    technician ? "Quality check failed — rework required" : "Quality check failed",
                    technician
                            ? "Rework is required" + ref + "."
                            : "Quality check failed and rework is required" + ref + ".");

            case INVOICE_GENERATED -> new Rendered(
                    customer ? "Your invoice is ready" : "Invoice generated",
                    customer
                            ? "Your invoice is ready for review" + ref + "."
                            : "An invoice has been generated" + ref + ".");
            case INVOICE_ACCEPTED -> new Rendered(
                    "Invoice accepted",
                    "The customer accepted the invoice" + ref + ".");
            case PAYMENT_RECEIVED -> new Rendered(
                    "Payment received",
                    customer
                            ? "Your payment has been received" + ref + "."
                            : "Payment has been received" + ref + ".");

            case VEHICLE_READY_FOR_DELIVERY -> new Rendered(
                    customer ? "Your vehicle is ready for delivery" : "Vehicle ready for delivery",
                    customer
                            ? "Your vehicle is ready" + ref + ". Open the job card to choose collection at the garage or delivery."
                            : "A vehicle is ready for delivery" + ref + ".");
            case VEHICLE_DELIVERED -> new Rendered(
                    customer ? "Your vehicle has been delivered" : "Vehicle delivered",
                    customer
                            ? "Your vehicle has been delivered" + ref + "."
                            : "A vehicle has been delivered" + ref + ".");
            case JOB_CLOSED -> new Rendered(
                    "Job closed",
                    "A job card has been closed" + ref + ".");
            // Deliberately generic: the message text never travels in a push payload.
            case CHAT_MESSAGE_RECEIVED -> new Rendered(
                    "New message",
                    "You have a new message" + ref + ".");
        };
    }

    /**
     * The customer's rework copy, or null to fall through to the normal text. Uses only yes/no facts about the
     * event's own record (supplementary estimate, replacement invoice, rework after a failed check).
     */
    private Rendered customerReworkWording(NotificationEventType type, Map<String, Object> facts, String ref) {

        return switch (type) {
            case ESTIMATE_READY_FOR_APPROVAL -> supplementary(facts)
                    ? new Rendered("Additional approval required",
                    "Please review the additional work identified during your vehicle's repair" + ref + ".")
                    : null;
            case ESTIMATE_APPROVED -> supplementary(facts)
                    ? new Rendered("Additional work approved",
                    "Your approval has been recorded" + ref
                            + ". The team can proceed with the approved additional work.")
                    : null;
            // Not routed to customers today (NotificationRecipientResolver); worded for them should that change.
            case ESTIMATE_REJECTED -> supplementary(facts)
                    ? new Rendered("Additional work declined",
                    "Your decision has been recorded" + ref
                            + ". The team will continue with the authorised work where possible.")
                    : null;
            // Not routed to customers today; never "failed" / "rework" wording for a customer.
            case QUALITY_CHECK_FAILED -> new Rendered("Additional quality work in progress",
                    "Our team is addressing an item identified during the quality check" + ref + ".");
            case QUALITY_CHECK_PASSED -> new Rendered("Quality check completed",
                    "Your vehicle has passed its quality check" + ref + ".");
            case JOB_REPAIR_COMPLETED -> customerContext != null
                    && customerContext.isReworkAfterFailedQualityCheck(asLong(facts, NotificationFacts.JOB_CARD_ID))
                    ? new Rendered("Final quality check",
                    "The additional work is complete and your vehicle is undergoing another check" + ref + ".")
                    : null;
            case INVOICE_GENERATED -> customerContext != null
                    && customerContext.isReplacementInvoice(asLong(facts, NotificationFacts.ENTITY_ID))
                    ? new Rendered("Updated invoice available",
                    "The previous invoice has been cancelled and replaced" + ref
                            + ". Please review the current invoice.")
                    : null;
            default -> null;
        };
    }

    private boolean supplementary(Map<String, Object> facts) {
        return customerContext != null
                && customerContext.isSupplementaryEstimate(asLong(facts, NotificationFacts.ENTITY_ID));
    }

    private static Long asLong(Map<String, Object> facts, String key) {
        Object value = facts == null ? null : facts.get(key);
        if (value instanceof Number number) {
            return number.longValue();
        }
        if (value instanceof String text && !text.isBlank()) {
            try {
                return Long.parseLong(text.trim());
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }
}
