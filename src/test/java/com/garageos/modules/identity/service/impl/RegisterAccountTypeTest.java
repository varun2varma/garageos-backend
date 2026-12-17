package com.garageos.modules.identity.service.impl;

import com.garageos.core.enums.identity.RoleCode;
import com.garageos.modules.customer.service.CustomerService;
import com.garageos.modules.identity.dto.request.RegisterRequest;
import com.garageos.modules.identity.entity.Role;
import com.garageos.modules.identity.entity.User;
import com.garageos.modules.identity.repository.AccountDeletionRequestRepository;
import com.garageos.modules.identity.repository.PasswordResetTokenRepository;
import com.garageos.modules.identity.repository.RoleRepository;
import com.garageos.modules.identity.repository.UserRepository;
import com.garageos.modules.identity.repository.UserSessionRepository;
import com.garageos.modules.identity.security.jwt.JwtService;
import com.garageos.modules.identity.security.service.GarageUserDetailsService;
import com.garageos.modules.identity.service.PasswordResetNotificationService;
import com.garageos.modules.otp.service.OtpService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Public sign-up creates a customer atomically; business and staff sign-ups stay role-less until their next step. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class RegisterAccountTypeTest {

    @Mock private AuthenticationManager authenticationManager;
    @Mock private JwtService jwtService;
    @Mock private UserRepository userRepository;
    @Mock private OtpService otpService;
    @Mock private UserSessionRepository userSessionRepository;
    @Mock private GarageUserDetailsService userDetailsService;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private RoleRepository roleRepository;
    @Mock private PasswordResetTokenRepository passwordResetTokenRepository;
    @Mock private PasswordResetNotificationService passwordResetNotificationService;
    @Mock private AccountDeletionRequestRepository accountDeletionRequestRepository;
    @Mock private CustomerService customerService;

    private AuthServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new AuthServiceImpl(authenticationManager, jwtService, userRepository, otpService,
                userSessionRepository, userDetailsService, passwordEncoder, roleRepository, passwordResetTokenRepository,
                passwordResetNotificationService, accountDeletionRequestRepository);
        ReflectionTestUtils.setField(service, "customerService", customerService);
        when(otpService.isEnabled()).thenReturn(false);
        when(passwordEncoder.encode(any())).thenReturn("hash");
        Role user = new Role();
        ReflectionTestUtils.setField(user, "code", RoleCode.USER);
        when(roleRepository.findByCode(RoleCode.USER)).thenReturn(Optional.of(user));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            ReflectionTestUtils.setField(u, "id", 42L);
            return u;
        });
    }

    private RegisterRequest request(String accountType) {
        RegisterRequest r = new RegisterRequest();
        r.setFirstName("Deepa");
        r.setLastName("Rao");
        r.setMobile("9000000099");
        r.setEmail("deepa@example.test");
        r.setUsername("deepa.new");
        r.setPassword("Secret#123");
        r.setAccountType(accountType);
        return r;
    }

    @Test
    void aSignUpWithoutAnAccountTypeIsACustomerSignUp() {
        service.register(request(null));
        verify(customerService).activateCustomer(42L);
    }

    @Test
    void anExplicitCustomerSignUpActivatesTheCustomerRole() {
        service.register(request("CUSTOMER"));
        verify(customerService).activateCustomer(42L);
    }

    @Test
    void businessAndStaffSignUpsAreNotMadeCustomers() {
        service.register(request("BUSINESS"));
        service.register(request("STAFF"));
        verify(customerService, never()).activateCustomer(anyLong());
    }
}
