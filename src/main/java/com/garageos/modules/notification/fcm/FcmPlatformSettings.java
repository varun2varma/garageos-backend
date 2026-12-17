package com.garageos.modules.notification.fcm;

import com.garageos.core.enums.notification.DevicePlatform;

/**
 * Platform-specific delivery settings for one {@link FcmSender.Message}, kept
 * as plain values so they can be unit tested without the Firebase SDK (whose
 * message objects expose no public getters). {@link FirebaseFcmSender} maps
 * these straight onto the SDK's {@code AndroidConfig} / {@code ApnsConfig}.
 *
 * <ul>
 *   <li>ANDROID (and a missing platform, for callers that predate it): exactly
 *       the previous behaviour - Android config with the existing priority and
 *       channel id, no APNs config.</li>
 *   <li>IOS: no Android config and no channel id; APNs priority 10 for high
 *       priority messages and 5 otherwise, and the default alert sound. No
 *       badge count and no mutable-content flag.</li>
 * </ul>
 */
public record FcmPlatformSettings(
        boolean attachAndroidConfig,
        boolean androidHighPriority,
        String androidChannelId,
        boolean attachApnsConfig,
        String apnsPriority,
        String apsSound) {

    public static final String APNS_PRIORITY_HIGH = "10";
    public static final String APNS_PRIORITY_NORMAL = "5";
    public static final String APS_DEFAULT_SOUND = "default";

    public static FcmPlatformSettings forMessage(FcmSender.Message message) {
        if (message.platform() == DevicePlatform.IOS) {
            return new FcmPlatformSettings(
                    false,
                    false,
                    null,
                    true,
                    message.highPriority() ? APNS_PRIORITY_HIGH : APNS_PRIORITY_NORMAL,
                    APS_DEFAULT_SOUND);
        }
        return new FcmPlatformSettings(
                true,
                message.highPriority(),
                message.androidChannelId(),
                false,
                null,
                null);
    }
}
