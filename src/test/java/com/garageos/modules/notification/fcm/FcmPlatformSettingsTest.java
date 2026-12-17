package com.garageos.modules.notification.fcm;

import static org.assertj.core.api.Assertions.assertThat;

import com.garageos.core.enums.notification.DevicePlatform;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * The Firebase SDK's message objects expose no public getters, so the
 * platform rules are asserted on {@link FcmPlatformSettings}, the plain values
 * {@link FirebaseFcmSender} maps one-to-one onto AndroidConfig / ApnsConfig.
 */
class FcmPlatformSettingsTest {

    private static FcmSender.Message message(DevicePlatform platform, boolean high, String channel) {
        return new FcmSender.Message(
                "tok", "Title", "Body", Map.of("type", "TRIP_STARTED"), high, channel, platform);
    }

    @Test
    void android_keepsChannelIdAndPriority_andHasNoApnsConfig() {
        FcmPlatformSettings urgent = FcmPlatformSettings.forMessage(
                message(DevicePlatform.ANDROID, true, "garagest_urgent"));
        assertThat(urgent.attachAndroidConfig()).isTrue();
        assertThat(urgent.androidHighPriority()).isTrue();
        assertThat(urgent.androidChannelId()).isEqualTo("garagest_urgent");
        assertThat(urgent.attachApnsConfig()).isFalse();
        assertThat(urgent.apnsPriority()).isNull();
        assertThat(urgent.apsSound()).isNull();

        FcmPlatformSettings normal = FcmPlatformSettings.forMessage(
                message(DevicePlatform.ANDROID, false, "garagest_default"));
        assertThat(normal.androidHighPriority()).isFalse();
        assertThat(normal.androidChannelId()).isEqualTo("garagest_default");

        FcmPlatformSettings low = FcmPlatformSettings.forMessage(
                message(DevicePlatform.ANDROID, false, "garagest_low"));
        assertThat(low.androidChannelId()).isEqualTo("garagest_low");
    }

    @Test
    void missingPlatform_behavesAsAndroid() {
        FcmPlatformSettings settings = FcmPlatformSettings.forMessage(message(null, true, "garagest_urgent"));
        assertThat(settings.attachAndroidConfig()).isTrue();
        assertThat(settings.androidChannelId()).isEqualTo("garagest_urgent");
        assertThat(settings.attachApnsConfig()).isFalse();
    }

    @Test
    void ios_hasNoAndroidConfigAndNoChannelId_evenIfOneIsPassed() {
        FcmPlatformSettings settings = FcmPlatformSettings.forMessage(
                message(DevicePlatform.IOS, true, "garagest_urgent"));
        assertThat(settings.attachAndroidConfig()).isFalse();
        assertThat(settings.androidChannelId()).isNull();
        assertThat(settings.androidHighPriority()).isFalse();
    }

    @Test
    void ios_apnsPriorityIs10ForHighAnd5Otherwise() {
        assertThat(FcmPlatformSettings.forMessage(message(DevicePlatform.IOS, true, null)).apnsPriority())
                .isEqualTo("10");
        assertThat(FcmPlatformSettings.forMessage(message(DevicePlatform.IOS, false, null)).apnsPriority())
                .isEqualTo("5");
    }

    @Test
    void ios_attachesApnsConfigWithDefaultSound() {
        FcmPlatformSettings settings = FcmPlatformSettings.forMessage(message(DevicePlatform.IOS, false, null));
        assertThat(settings.attachApnsConfig()).isTrue();
        assertThat(settings.apsSound()).isEqualTo("default");
    }
}
