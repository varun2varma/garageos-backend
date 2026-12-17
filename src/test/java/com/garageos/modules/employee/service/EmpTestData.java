package com.garageos.modules.employee.service;

import com.garageos.core.enums.JobAssignmentStatus;
import com.garageos.core.enums.JobAssignmentType;
import com.garageos.core.enums.garagemembership.GarageMembershipStatus;
import com.garageos.core.enums.identity.RoleCode;
import com.garageos.modules.garage.entity.Garage;
import com.garageos.modules.garagemembership.entity.GarageMembership;
import com.garageos.modules.identity.entity.User;
import com.garageos.modules.identity.security.principal.GarageUserPrincipal;
import com.garageos.modules.jobassignment.entity.JobAssignment;
import com.garageos.modules.jobcard.entity.JobCard;
import com.garageos.modules.vehicle.entity.Vehicle;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Shared fixtures for the people / attendance unit tests. Server zone UTC; garages default to Asia/Kolkata. */
public final class EmpTestData {

    private EmpTestData() {
    }

    /** 2026-12-17 04:00 UTC = 09:30 IST on 17 Dec. */
    public static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-17T04:00:00Z"), ZoneId.of("UTC"));

    /** Stored (server-zone, UTC) timestamp. */
    public static LocalDateTime utc(String iso) {
        return LocalDateTime.parse(iso);
    }

    public static Garage garage(long id, String name) {
        Garage g = new Garage();
        ReflectionTestUtils.setField(g, "id", id);
        ReflectionTestUtils.setField(g, "garageName", name);
        ReflectionTestUtils.setField(g, "garageCode", "G" + id);
        return g;
    }

    public static User user(long id, String first, String last) {
        User u = new User();
        ReflectionTestUtils.setField(u, "id", id);
        u.setFirstName(first);
        u.setLastName(last);
        u.setMobile("98480" + String.format("%05d", id));
        return u;
    }

    public static GarageMembership member(Garage g, User u, GarageMembershipStatus status) {
        GarageMembership m = new GarageMembership();
        m.setGarage(g);
        m.setUser(u);
        m.setStatus(status);
        m.setEmployeeCode(g.getGarageCode() + "-EMP" + u.getId());
        return m;
    }

    public static GarageUserPrincipal principal(long id, Long garageId, RoleCode... roles) {
        GarageUserPrincipal p = mock(GarageUserPrincipal.class);
        when(p.getId()).thenReturn(id);
        when(p.getGarageId()).thenReturn(garageId);
        Set<String> names = Arrays.stream(roles).map(Enum::name).collect(Collectors.toSet());
        when(p.getRoles()).thenReturn(names);
        return p;
    }

    public static JobAssignment assignment(long id, Garage g, User u, JobAssignmentStatus status,
                                           LocalDateTime assigned, LocalDateTime accepted,
                                           LocalDateTime started, LocalDateTime completed,
                                           Double estimated, Double actual) {
        JobCard jc = new JobCard();
        ReflectionTestUtils.setField(jc, "id", 500 + id);
        jc.setJobCardNumber("JC-" + (500 + id));
        Vehicle v = new Vehicle();
        ReflectionTestUtils.setField(v, "registrationNumber", "TS09AB" + id);
        jc.setVehicle(v);

        JobAssignment a = new JobAssignment();
        ReflectionTestUtils.setField(a, "id", id);
        a.setGarage(g);
        a.setUser(u);
        a.setJobCard(jc);
        a.setStatus(status);
        a.setAssignmentType(JobAssignmentType.TECHNICIAN);
        a.setAssignedAt(assigned);
        a.setAcceptedAt(accepted);
        a.setStartedAt(started);
        a.setCompletedAt(completed);
        a.setEstimatedHours(estimated);
        a.setActualHours(actual);
        return a;
    }
}
