package com.garageos.modules.notification.event;

/** Keys of the small id-only fact map stored with an outbox event. */
public final class NotificationFacts {

    private NotificationFacts() {
    }

    public static final String ACTOR_USER_ID = "actorUserId";
    public static final String JOB_CARD_NUMBER = "jobCardNumber";
    public static final String CUSTOMER_ID = "customerId";
    public static final String DRIVER_USER_ID = "driverUserId";
    /** List of user ids captured at event time (e.g. before a QC reset). */
    public static final String TECHNICIAN_USER_IDS = "technicianUserIds";
    public static final String BOOKING_ID = "bookingId";
    public static final String TRIP_ID = "tripId";

    /** Chat: the participants the chat service already authorised (sender excluded). Ids only, never the message text. */
    public static final String CHAT_RECIPIENT_USER_IDS = "chatRecipientUserIds";

    /**
     * Added by the worker at fan-out (never stored in the outbox payload): the outbox row's entity id and job card id,
     * so the template factory can choose customer wording that depends on the record (e.g. a replacement invoice).
     */
    public static final String ENTITY_ID = "entityId";
    public static final String JOB_CARD_ID = "jobCardId";
}
