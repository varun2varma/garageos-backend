package com.garageos.modules.garagemembership.service.impl;

import com.garageos.core.enums.garagemembership.GarageMembershipStatus;
import com.garageos.modules.garage.repository.GarageRepository;
import com.garageos.modules.garagemembership.dto.response.GarageMembershipResponse;
import com.garageos.modules.garagemembership.entity.GarageMembership;
import com.garageos.modules.garagemembership.mapper.GarageMembershipMapper;
import com.garageos.modules.garagemembership.repository.GarageMembershipRepository;
import com.garageos.modules.identity.entity.User;
import com.garageos.modules.identity.repository.RoleRepository;
import com.garageos.modules.identity.repository.UserRepository;
import com.garageos.modules.identity.repository.UserRoleRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;

/** GET /garage-memberships/my stays ACTIVE-only by default; includePending adds PENDING (never REJECTED etc.). */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class MyMembershipsIncludePendingTest {

    @Mock private GarageMembershipRepository membershipRepository;
    @Mock private GarageRepository garageRepository;
    @Mock private UserRepository userRepository;
    @Mock private RoleRepository roleRepository;
    @Mock private UserRoleRepository userRoleRepository;
    @Mock private GarageMembershipMapper mapper;

    private GarageMembershipServiceImpl service;

    private static GarageMembership membership(long id, GarageMembershipStatus status) {
        User user = new User();
        user.setId(7L);
        GarageMembership m = new GarageMembership();
        m.setId(id);
        m.setUser(user);
        m.setStatus(status);
        return m;
    }

    @BeforeEach
    void setUp() {
        service = new GarageMembershipServiceImpl(membershipRepository, garageRepository, userRepository,
                roleRepository, userRoleRepository, mapper);
        when(membershipRepository.findByUser_Id(7L)).thenReturn(List.of(
                membership(1, GarageMembershipStatus.ACTIVE),
                membership(2, GarageMembershipStatus.PENDING),
                membership(3, GarageMembershipStatus.REJECTED)));
        when(userRoleRepository.findByUserId(anyLong())).thenReturn(List.of());
        when(mapper.toResponse(any())).thenAnswer(inv -> {
            GarageMembership m = inv.getArgument(0);
            GarageMembershipResponse r = new GarageMembershipResponse();
            r.setId(m.getId());
            return r;
        });
    }

    @Test
    void defaultIsActiveOnly() {
        assertThat(service.getMyMemberships(7L)).extracting(GarageMembershipResponse::getId).containsExactly(1L);
        assertThat(service.getMyMemberships(7L, false)).extracting(GarageMembershipResponse::getId).containsExactly(1L);
    }

    @Test
    void includePendingAddsPendingButNeverRejected() {
        assertThat(service.getMyMemberships(7L, true)).extracting(GarageMembershipResponse::getId)
                .containsExactly(1L, 2L);
    }
}
