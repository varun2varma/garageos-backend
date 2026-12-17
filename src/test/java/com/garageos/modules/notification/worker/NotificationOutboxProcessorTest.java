package com.garageos.modules.notification.worker;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.garageos.core.enums.notification.DevicePlatform;
import com.garageos.core.enums.notification.NotificationDeliveryStatus;
import com.garageos.core.enums.notification.NotificationEventType;
import com.garageos.core.enums.notification.NotificationOutboxStatus;
import com.garageos.core.enums.notification.NotificationPriority;
import com.garageos.modules.notification.config.NotificationProperties;
import com.garageos.modules.notification.entity.DeviceToken;
import com.garageos.modules.notification.entity.Notification;
import com.garageos.modules.notification.entity.NotificationDelivery;
import com.garageos.modules.notification.entity.NotificationOutbox;
import com.garageos.modules.notification.fcm.FcmSender;
import com.garageos.modules.notification.repository.DeviceTokenRepository;
import com.garageos.modules.notification.repository.NotificationDeliveryRepository;
import com.garageos.modules.notification.repository.NotificationOutboxRepository;
import com.garageos.modules.notification.repository.NotificationRepository;
import com.garageos.modules.notification.service.NotificationPersona;
import com.garageos.modules.notification.service.NotificationRecipient;
import com.garageos.modules.notification.service.NotificationRecipientResolver;
import com.garageos.modules.notification.service.NotificationTemplateFactory;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Covers what the worker hands to FCM (platform, channel id, priority, text,
 * data), fan-out to every active device, and invalid-token handling. The
 * Firebase SDK itself is not involved; see FcmPlatformSettingsTest for the
 * per-platform message rules.
 */
@ExtendWith(MockitoExtension.class)
class NotificationOutboxProcessorTest {

    @Mock private NotificationOutboxRepository outboxRepository;
    @Mock private NotificationRepository notificationRepository;
    @Mock private NotificationDeliveryRepository deliveryRepository;
    @Mock private DeviceTokenRepository deviceTokenRepository;
    @Mock private NotificationRecipientResolver recipientResolver;
    @Mock private NotificationTemplateFactory templateFactory;
    @Mock private NotificationProperties properties;
    @Mock private FcmSender fcmSender;

    private NotificationOutboxProcessor processor;

    @BeforeEach
    void setUp() {
        processor = new NotificationOutboxProcessor(
                outboxRepository,
                notificationRepository,
                deliveryRepository,
                deviceTokenRepository,
                recipientResolver,
                templateFactory,
                properties,
                fcmSender);
    }

    private static DeviceToken token(long id, DevicePlatform platform, boolean active) {
        DeviceToken t = DeviceToken.builder()
                .userId(7L)
                .token("test-token-" + id)
                .platform(platform)
                .active(active)
                .build();
        t.setId(id);
        return t;
    }

    private static Notification notification(NotificationPriority priority) {
        Notification n = Notification.builder()
                .userId(7L)
                .garageId(11L)
                .type(NotificationEventType.TRIP_STARTED)
                .category(NotificationEventType.TRIP_STARTED.getCategory())
                .priority(priority)
                .title("Trip started")
                .message("Your driver is on the way")
                .entityType("TRIP")
                .entityId(21L)
                .jobCardId(31L)
                .eventKey("evt-1")
                .build();
        n.setId(3L);
        return n;
    }

    private static NotificationDelivery delivery() {
        NotificationDelivery d = NotificationDelivery.builder()
                .notificationId(3L)
                .deviceTokenId(2L)
                .nextAttemptAt(LocalDateTime.now())
                .build();
        d.setId(100L);
        return d;
    }

    private FcmSender.Message claimOne(DeviceToken token, Notification notification) {
        NotificationDelivery d = delivery();
        when(deliveryRepository.lockDueBatch(any(LocalDateTime.class), anyInt())).thenReturn(List.of(d));
        when(deviceTokenRepository.findById(2L)).thenReturn(Optional.of(token));
        when(notificationRepository.findById(3L)).thenReturn(Optional.of(notification));

        List<NotificationOutboxProcessor.PendingSend> sends = processor.claimDeliveries();

        assertThat(sends).hasSize(1);
        assertThat(sends.get(0).deliveryId()).isEqualTo(100L);
        return sends.get(0).message();
    }

    // ------------------------------------------------------- toMessage ----

    @Test
    void iosToken_isSentWithIosPlatformAndNoChannelId() {
        FcmSender.Message message = claimOne(token(2L, DevicePlatform.IOS, true),
                notification(NotificationPriority.HIGH));

        assertThat(message.platform()).isEqualTo(DevicePlatform.IOS);
        assertThat(message.androidChannelId()).isNull();
        assertThat(message.highPriority()).isTrue();
    }

    @Test
    void androidToken_isSentWithAndroidPlatformAndExistingChannelIds() {
        assertThat(claimOne(token(2L, DevicePlatform.ANDROID, true), notification(NotificationPriority.HIGH)))
                .satisfies(m -> {
                    assertThat(m.platform()).isEqualTo(DevicePlatform.ANDROID);
                    assertThat(m.androidChannelId()).isEqualTo("garagest_urgent");
                    assertThat(m.highPriority()).isTrue();
                });
    }

    @Test
    void androidChannelAndPriority_perNotificationPriority_areUnchanged() {
        assertThat(claimOne(token(2L, DevicePlatform.ANDROID, true), notification(NotificationPriority.NORMAL)))
                .satisfies(m -> {
                    assertThat(m.androidChannelId()).isEqualTo("garagest_default");
                    assertThat(m.highPriority()).isFalse();
                });
    }

    @Test
    void androidLowPriority_usesLowChannel() {
        assertThat(claimOne(token(2L, DevicePlatform.ANDROID, true), notification(NotificationPriority.LOW)))
                .satisfies(m -> {
                    assertThat(m.androidChannelId()).isEqualTo("garagest_low");
                    assertThat(m.highPriority()).isFalse();
                });
    }

    @Test
    void titleBodyAndData_areTheSameOnBothPlatforms() {
        for (DevicePlatform platform : DevicePlatform.values()) {
            FcmSender.Message m = claimOne(token(2L, platform, true), notification(NotificationPriority.NORMAL));

            assertThat(m.token()).isEqualTo("test-token-2");
            assertThat(m.title()).isEqualTo("Trip started");
            assertThat(m.body()).isEqualTo("Your driver is on the way");
            assertThat(m.data())
                    .containsEntry("notificationId", "3")
                    .containsEntry("type", "TRIP_STARTED")
                    .containsEntry("entityType", "TRIP")
                    .containsEntry("entityId", "21")
                    .containsEntry("jobCardId", "31")
                    .containsEntry("garageId", "11")
                    .hasSize(6);
        }
    }

    @Test
    void inactiveToken_isNotSent_andItsDeliveryIsMarkedInvalid() {
        NotificationDelivery d = delivery();
        when(deliveryRepository.lockDueBatch(any(LocalDateTime.class), anyInt())).thenReturn(List.of(d));
        when(deviceTokenRepository.findById(2L)).thenReturn(Optional.of(token(2L, DevicePlatform.IOS, false)));
        when(notificationRepository.findById(3L)).thenReturn(Optional.of(notification(NotificationPriority.NORMAL)));

        assertThat(processor.claimDeliveries()).isEmpty();
        assertThat(d.getStatus()).isEqualTo(NotificationDeliveryStatus.INVALID_TOKEN);
    }

    // ---------------------------------------------------------- fan-out ----

    private NotificationOutbox outbox() {
        NotificationOutbox o = NotificationOutbox.builder()
                .eventKey("evt-1")
                .eventType(NotificationEventType.TRIP_STARTED)
                .garageId(11L)
                .entityType("TRIP")
                .entityId(21L)
                .jobCardId(31L)
                .payload("{}")
                .status(NotificationOutboxStatus.PROCESSING)
                .nextAttemptAt(LocalDateTime.now())
                .build();
        o.setId(5L);
        return o;
    }

    private void stubRecipientAndNotification() {
        when(outboxRepository.findById(5L)).thenReturn(Optional.of(outbox()));
        when(recipientResolver.resolve(eq(NotificationEventType.TRIP_STARTED), eq(11L), any()))
                .thenReturn(List.of(new NotificationRecipient(7L, NotificationPersona.CUSTOMER)));
        when(templateFactory.render(eq(NotificationEventType.TRIP_STARTED), eq(NotificationPersona.CUSTOMER), any()))
                .thenReturn(new NotificationTemplateFactory.Rendered("Trip started", "On the way"));
        when(notificationRepository.insertIfAbsent(
                any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(100L);
    }

    @Test
    void fanOut_createsADeliveryForEveryActiveDevice_acrossPlatforms() {
        stubRecipientAndNotification();
        when(fcmSender.isAvailable()).thenReturn(true);
        when(deviceTokenRepository.findByUserIdAndActiveTrue(7L)).thenReturn(List.of(
                token(1L, DevicePlatform.ANDROID, true),
                token(2L, DevicePlatform.IOS, true)));

        processor.fanOut(5L);

        verify(deliveryRepository).insertIfAbsent(eq(100L), eq(1L), any());
        verify(deliveryRepository).insertIfAbsent(eq(100L), eq(2L), any());
    }

    @Test
    void fanOut_createsNoDeliveries_whenPushIsUnavailable() {
        stubRecipientAndNotification();
        when(fcmSender.isAvailable()).thenReturn(false);

        processor.fanOut(5L);

        verify(deliveryRepository, never()).insertIfAbsent(any(), any(), any());
        verify(deviceTokenRepository, never()).findByUserIdAndActiveTrue(any());
    }

    // ---------------------------------------------------- invalid token ----

    @Test
    void invalidTokenResult_deactivatesThatTokenAndMarksTheDelivery() {
        NotificationDelivery d = delivery();
        DeviceToken t = token(2L, DevicePlatform.IOS, true);
        when(deliveryRepository.findById(100L)).thenReturn(Optional.of(d));
        when(deviceTokenRepository.findById(2L)).thenReturn(Optional.of(t));

        processor.recordDeliveryResult(100L, new FcmSender.Result(FcmSender.Status.INVALID_TOKEN, "UNREGISTERED"));

        assertThat(t.getActive()).isFalse();
        assertThat(d.getStatus()).isEqualTo(NotificationDeliveryStatus.INVALID_TOKEN);
        verify(deviceTokenRepository).save(t);
    }

    @Test
    void successResult_leavesTheTokenActive() {
        NotificationDelivery d = delivery();
        when(deliveryRepository.findById(100L)).thenReturn(Optional.of(d));

        processor.recordDeliveryResult(100L, FcmSender.Result.success());

        assertThat(d.getStatus()).isEqualTo(NotificationDeliveryStatus.SENT);
        verify(deviceTokenRepository, never()).save(any());
    }
}
