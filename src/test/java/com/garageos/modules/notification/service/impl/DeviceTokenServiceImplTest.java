package com.garageos.modules.notification.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.garageos.core.enums.notification.DevicePlatform;
import com.garageos.core.exception.BusinessException;
import com.garageos.modules.notification.dto.DeviceTokenResponse;
import com.garageos.modules.notification.dto.RegisterDeviceRequest;
import com.garageos.modules.notification.entity.DeviceToken;
import com.garageos.modules.notification.repository.DeviceTokenRepository;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class DeviceTokenServiceImplTest {

    @Mock private DeviceTokenRepository repository;

    private DeviceTokenServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new DeviceTokenServiceImpl(repository);
    }

    private void saveReturnsArgument() {
        when(repository.save(any(DeviceToken.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    private DeviceToken savedToken() {
        ArgumentCaptor<DeviceToken> captor = ArgumentCaptor.forClass(DeviceToken.class);
        verify(repository).save(captor.capture());
        return captor.getValue();
    }

    @Test
    void registersAnIosDevice_withPlatformIos() {
        when(repository.findByToken("tok-ios")).thenReturn(Optional.empty());
        saveReturnsArgument();

        DeviceTokenResponse response = service.register(7L, new RegisterDeviceRequest("tok-ios", "IOS", "1.0.48"));

        assertThat(response.platform()).isEqualTo("IOS");
        assertThat(response.active()).isTrue();
        DeviceToken saved = savedToken();
        assertThat(saved.getPlatform()).isEqualTo(DevicePlatform.IOS);
        assertThat(saved.getUserId()).isEqualTo(7L);
        assertThat(saved.getAppVersion()).isEqualTo("1.0.48");
    }

    @Test
    void platformIsCaseInsensitive_andMissingPlatformDefaultsToAndroid() {
        when(repository.findByToken("a")).thenReturn(Optional.empty());
        when(repository.findByToken("b")).thenReturn(Optional.empty());
        saveReturnsArgument();

        assertThat(service.register(7L, new RegisterDeviceRequest("a", "ios", null)).platform()).isEqualTo("IOS");
        assertThat(service.register(7L, new RegisterDeviceRequest("b", null, null)).platform()).isEqualTo("ANDROID");
    }

    @Test
    void unknownPlatform_isRejected_andNothingIsSaved() {
        // The platform is validated before any repository access.
        assertThatThrownBy(() -> service.register(7L, new RegisterDeviceRequest("tok", "WINDOWS", null)))
                .isInstanceOf(BusinessException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void sameUserCanRegisterAnAndroidAndAnIosDevice() {
        when(repository.findByToken("tok-android")).thenReturn(Optional.empty());
        when(repository.findByToken("tok-ios")).thenReturn(Optional.empty());
        saveReturnsArgument();

        DeviceTokenResponse android = service.register(7L, new RegisterDeviceRequest("tok-android", "ANDROID", null));
        DeviceTokenResponse ios = service.register(7L, new RegisterDeviceRequest("tok-ios", "IOS", null));

        assertThat(android.platform()).isEqualTo("ANDROID");
        assertThat(ios.platform()).isEqualTo("IOS");
    }

    @Test
    void reassigningAToken_movesItToTheNewUser_withTheNewPlatform_andReactivatesIt() {
        DeviceToken existing = DeviceToken.builder()
                .userId(1L)
                .token("shared")
                .platform(DevicePlatform.ANDROID)
                .active(false)
                .build();
        when(repository.findByToken("shared")).thenReturn(Optional.of(existing));
        saveReturnsArgument();

        service.register(2L, new RegisterDeviceRequest("shared", "IOS", "1.0.48"));

        DeviceToken saved = savedToken();
        assertThat(saved).isSameAs(existing);
        assertThat(saved.getUserId()).isEqualTo(2L);
        assertThat(saved.getPlatform()).isEqualTo(DevicePlatform.IOS);
        assertThat(saved.getActive()).isTrue();
    }

    @Test
    void unregister_deactivatesOnlyATokenOwnedByTheCaller() {
        DeviceToken mine = DeviceToken.builder()
                .userId(7L).token("mine").platform(DevicePlatform.IOS).active(true).build();
        when(repository.findByToken("mine")).thenReturn(Optional.of(mine));

        service.unregister(7L, "mine");

        assertThat(mine.getActive()).isFalse();
        verify(repository).save(mine);
    }

    @Test
    void unregister_ignoresSomeoneElsesToken_andUnknownTokens() {
        DeviceToken theirs = DeviceToken.builder()
                .userId(9L).token("theirs").platform(DevicePlatform.ANDROID).active(true).build();
        when(repository.findByToken("theirs")).thenReturn(Optional.of(theirs));
        when(repository.findByToken("unknown")).thenReturn(Optional.empty());

        service.unregister(7L, "theirs");
        service.unregister(7L, "unknown");
        service.unregister(7L, " ");

        assertThat(theirs.getActive()).isTrue();
        verify(repository, never()).save(any());
    }
}
