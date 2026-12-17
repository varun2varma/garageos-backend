package com.garageos.modules.attendance.service;

import com.garageos.core.enums.attendance.AttendanceEventType;
import com.garageos.core.enums.attendance.AttendanceSource;
import com.garageos.core.enums.attendance.AttendanceStatus;
import com.garageos.core.enums.garagemembership.GarageMembershipStatus;
import com.garageos.core.enums.identity.RoleCode;
import com.garageos.core.exception.BusinessException;
import com.garageos.core.exception.ConflictException;
import com.garageos.core.exception.ResourceNotFoundException;
import com.garageos.core.security.GarageScope;
import com.garageos.modules.attendance.dto.request.AttendanceCorrectionRequest;
import com.garageos.modules.attendance.dto.request.AttendanceRecordRequest;
import com.garageos.modules.attendance.dto.response.AttendanceListResponse;
import com.garageos.modules.attendance.dto.response.AttendanceResponse;
import com.garageos.modules.attendance.dto.response.AttendanceTodayResponse;
import com.garageos.modules.attendance.entity.EmployeeAttendance;
import com.garageos.modules.attendance.entity.EmployeeAttendanceEvent;
import com.garageos.modules.attendance.repository.EmployeeAttendanceEventRepository;
import com.garageos.modules.attendance.repository.EmployeeAttendanceRepository;
import com.garageos.modules.attendance.service.impl.AttendanceServiceImpl;
import com.garageos.modules.employee.repository.EmployeeWorkReadRepository;
import com.garageos.modules.employee.service.GarageDays;
import com.garageos.modules.employee.service.StaffGarageScopeResolver;
import com.garageos.modules.garage.entity.Garage;
import com.garageos.modules.garage.repository.GarageRepository;
import com.garageos.modules.garagemembership.repository.GarageMembershipRepository;
import com.garageos.modules.identity.entity.User;
import com.garageos.modules.identity.repository.UserRepository;
import com.garageos.modules.identity.security.principal.GarageUserPrincipal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static com.garageos.modules.employee.service.EmpTestData.CLOCK;
import static com.garageos.modules.employee.service.EmpTestData.garage;
import static com.garageos.modules.employee.service.EmpTestData.member;
import static com.garageos.modules.employee.service.EmpTestData.principal;
import static com.garageos.modules.employee.service.EmpTestData.user;
import static com.garageos.modules.employee.service.EmpTestData.utc;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyIterable;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AttendanceServiceTest {

    @Mock private EmployeeAttendanceRepository attendance;
    @Mock private EmployeeAttendanceEventRepository events;
    @Mock private GarageMembershipRepository memberships;
    @Mock private UserRepository users;
    @Mock private EmployeeWorkReadRepository workRead;
    @Mock private GarageScope garageScope;
    @Mock private GarageRepository garages;

    private AttendanceService service;

    private final Garage g1 = garage(1, "Varun Motors");
    private final Garage g2 = garage(2, "Other Garage");
    private final User ravi = user(10, "Ravi", "Kumar");
    private final User mgr = user(20, "Meena", "Rao");

    /** 17 Dec 2026 in Asia/Kolkata (the garage default) at the fixed clock. */
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 17);

    @BeforeEach
    void setUp() {
        GarageDays days = new GarageDays(garages, CLOCK);
        service = new AttendanceServiceImpl(attendance, events, memberships, users, workRead,
                new StaffGarageScopeResolver(garageScope), days);

        when(garages.findAllById(anyIterable())).thenReturn(List.of(g1, g2));
        when(users.findAllById(anyIterable())).thenReturn(List.of(ravi, mgr));
        when(memberships.findByGarage_IdAndUser_Id(1L, 10L))
                .thenReturn(Optional.of(member(g1, ravi, GarageMembershipStatus.ACTIVE)));
        when(memberships.findByGarage_IdAndUser_Id(1L, 20L))
                .thenReturn(Optional.of(member(g1, mgr, GarageMembershipStatus.ACTIVE)));
        when(attendance.findByGarageIdAndUserIdAndWorkDate(any(), any(), any())).thenReturn(Optional.empty());
        when(attendance.saveAndFlush(any())).thenAnswer(inv -> withId(inv.getArgument(0), 77L));
        when(attendance.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(events.findByAttendanceIdInAndEventTypeOrderByOccurredAtAsc(anyCollection(), any())).thenReturn(List.of());
        when(garageScope.allowedGarageIds(any())).thenReturn(Set.of(1L));
    }

    private static EmployeeAttendance withId(EmployeeAttendance a, long id) {
        if (a.getId() == null) {
            ReflectionTestUtils.setField(a, "id", id);
        }
        return a;
    }

    private static EmployeeAttendance row(long id, long garageId, long userId, LocalDate date, AttendanceStatus status,
                                          String in, String out) {
        EmployeeAttendance a = new EmployeeAttendance();
        ReflectionTestUtils.setField(a, "id", id);
        a.setGarageId(garageId);
        a.setUserId(userId);
        a.setWorkDate(date);
        a.setStatus(status);
        a.setSource(AttendanceSource.SELF);
        a.setCheckInAt(in == null ? null : utc(in));
        a.setCheckOutAt(out == null ? null : utc(out));
        return a;
    }

    private EmployeeAttendanceEvent lastEvent() {
        ArgumentCaptor<EmployeeAttendanceEvent> captor = ArgumentCaptor.forClass(EmployeeAttendanceEvent.class);
        verify(events).save(captor.capture());
        return captor.getValue();
    }

    // ------------------------------------------------------------------ check-in / out

    @Test
    void checkInCreatesOneSelfRowForTheGarageLocalDateAndLogsTheEvent() {
        GarageUserPrincipal tech = principal(10, 1L, RoleCode.TECHNICIAN);

        AttendanceResponse r = service.checkIn(tech, null);

        assertThat(r.status()).isEqualTo("CHECKED_IN");
        assertThat(r.source()).isEqualTo("SELF");
        assertThat(r.workDate()).isEqualTo(TODAY);
        assertThat(r.checkInAt()).isEqualTo(utc("2026-12-17T04:00:00"));
        assertThat(r.presenceHours()).isNull();
        assertThat(r.employeeName()).isEqualTo("Ravi Kumar");

        EmployeeAttendanceEvent e = lastEvent();
        assertThat(e.getEventType()).isEqualTo(AttendanceEventType.CHECK_IN);
        assertThat(e.getRecordedBy()).isEqualTo(10L);
        assertThat(e.getNewStatus()).isEqualTo(AttendanceStatus.CHECKED_IN);
    }

    @Test
    void workDateIsTheGarageDateNotTheServerDate() {
        // 20:00 UTC on 16 Dec is 01:30 IST on 17 Dec.
        GarageDays late = new GarageDays(garages,
                java.time.Clock.fixed(java.time.Instant.parse("2026-12-16T20:00:00Z"), java.time.ZoneId.of("UTC")));
        service = new AttendanceServiceImpl(attendance, events, memberships, users, workRead,
                new StaffGarageScopeResolver(garageScope), late);

        assertThat(service.checkIn(principal(10, 1L, RoleCode.TECHNICIAN), null).workDate()).isEqualTo(TODAY);
    }

    @Test
    void checkInIsRefusedWithoutAnActiveMembership() {
        when(memberships.findByGarage_IdAndUser_Id(1L, 10L))
                .thenReturn(Optional.of(member(g1, ravi, GarageMembershipStatus.PENDING)));

        assertThatThrownBy(() -> service.checkIn(principal(10, 1L, RoleCode.TECHNICIAN), null))
                .isInstanceOf(BusinessException.class).hasMessageContaining("active members");
        verify(attendance, never()).saveAndFlush(any());
    }

    @Test
    void aSecondCheckInTheSameDayConflicts() {
        when(attendance.findByGarageIdAndUserIdAndWorkDate(1L, 10L, TODAY)).thenReturn(Optional.of(
                row(5, 1, 10, TODAY, AttendanceStatus.CHECKED_IN, "2026-12-17T03:30:00", null)));

        assertThatThrownBy(() -> service.checkIn(principal(10, 1L, RoleCode.TECHNICIAN), null))
                .isInstanceOf(ConflictException.class).hasMessageContaining("already checked in");
        verify(events, never()).save(any());
    }

    @Test
    void checkOutNeedsACheckIn() {
        assertThatThrownBy(() -> service.checkOut(principal(10, 1L, RoleCode.TECHNICIAN), null))
                .isInstanceOf(BusinessException.class).hasMessageContaining("not checked in");
    }

    @Test
    void checkOutClosesTodaysRowWithPresenceHours() {
        EmployeeAttendance open = row(5, 1, 10, TODAY, AttendanceStatus.CHECKED_IN, "2026-12-17T02:00:00", null);
        when(attendance.findByGarageIdAndUserIdAndWorkDate(1L, 10L, TODAY)).thenReturn(Optional.of(open));

        AttendanceResponse r = service.checkOut(principal(10, 1L, RoleCode.TECHNICIAN), null);

        assertThat(r.status()).isEqualTo("CHECKED_OUT");
        assertThat(r.checkOutAt()).isEqualTo(utc("2026-12-17T04:00:00"));
        assertThat(r.presenceHours()).isEqualTo(2.0);
        assertThat(lastEvent().getEventType()).isEqualTo(AttendanceEventType.CHECK_OUT);
    }

    @Test
    void checkOutClosesYesterdaysStillOpenRowForAnOvernightShift() {
        EmployeeAttendance open = row(4, 1, 10, TODAY.minusDays(1), AttendanceStatus.CHECKED_IN,
                "2026-12-16T15:00:00", null);
        when(attendance.findByGarageIdAndUserIdAndWorkDate(1L, 10L, TODAY.minusDays(1))).thenReturn(Optional.of(open));

        AttendanceResponse r = service.checkOut(principal(10, 1L, RoleCode.TECHNICIAN), null);

        assertThat(r.id()).isEqualTo(4L);
        assertThat(r.workDate()).isEqualTo(TODAY.minusDays(1));
        assertThat(r.status()).isEqualTo("CHECKED_OUT");
    }

    @Test
    void myTodayForSomeoneWithoutMembershipIsNotAMember() {
        AttendanceTodayResponse r = service.myToday(principal(99, 1L, RoleCode.TECHNICIAN), null);
        assertThat(r.member()).isFalse();
        assertThat(r.canCheckIn()).isFalse();
        assertThat(r.record()).isNull();
    }

    @Test
    void myTodayBeforeCheckInOffersCheckInOnly() {
        AttendanceTodayResponse r = service.myToday(principal(10, 1L, RoleCode.TECHNICIAN), null);
        assertThat(r.member()).isTrue();
        assertThat(r.workDate()).isEqualTo(TODAY);
        assertThat(r.garageName()).isEqualTo("Varun Motors");
        assertThat(r.canCheckIn()).isTrue();
        assertThat(r.canCheckOut()).isFalse();
    }

    // ------------------------------------------------------------------ corrections

    private AttendanceCorrectionRequest correction(String in, String out, String reason) {
        AttendanceCorrectionRequest req = new AttendanceCorrectionRequest();
        req.setCheckInAt(in == null ? null : OffsetDateTime.parse(in));
        req.setCheckOutAt(out == null ? null : OffsetDateTime.parse(out));
        req.setReason(reason);
        return req;
    }

    @Test
    void aManagerCorrectionKeepsTheReasonAndThePreviousValues() {
        EmployeeAttendance open = row(5, 1, 10, TODAY, AttendanceStatus.CHECKED_IN, "2026-12-17T03:30:00", null);
        when(attendance.findById(5L)).thenReturn(Optional.of(open));
        GarageUserPrincipal manager = principal(20, 1L, RoleCode.MANAGER);

        AttendanceResponse r = service.correct(manager, 5L,
                correction("2026-12-17T09:00:00+05:30", "2026-12-17T09:20:00+05:30", "Forgot to check out"));

        assertThat(r.status()).isEqualTo("CHECKED_OUT");
        assertThat(r.source()).isEqualTo("MANAGER");
        assertThat(r.checkInAt()).isEqualTo(utc("2026-12-17T03:30:00"));
        assertThat(r.checkOutAt()).isEqualTo(utc("2026-12-17T03:50:00"));

        EmployeeAttendanceEvent e = lastEvent();
        assertThat(e.getEventType()).isEqualTo(AttendanceEventType.CORRECTION);
        assertThat(e.getReason()).isEqualTo("Forgot to check out");
        assertThat(e.getRecordedBy()).isEqualTo(20L);
        assertThat(e.getPreviousStatus()).isEqualTo(AttendanceStatus.CHECKED_IN);
        assertThat(e.getPreviousCheckOutAt()).isNull();
        assertThat(e.getNewCheckOutAt()).isEqualTo(utc("2026-12-17T03:50:00"));
    }

    @Test
    void aRowOfAnotherGarageIsNotFound() {
        when(attendance.findById(6L)).thenReturn(Optional.of(
                row(6, 2, 10, TODAY, AttendanceStatus.CHECKED_IN, "2026-12-17T03:30:00", null)));

        assertThatThrownBy(() -> service.correct(principal(20, 1L, RoleCode.MANAGER), 6L,
                correction("2026-12-17T09:00:00+05:30", null, "x")))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void aManagerCannotCorrectTheirOwnAttendanceButTheOwnerCan() {
        when(attendance.findById(8L)).thenReturn(Optional.of(
                row(8, 1, 20, TODAY, AttendanceStatus.CHECKED_IN, "2026-12-17T03:30:00", null)));

        assertThatThrownBy(() -> service.correct(principal(20, 1L, RoleCode.MANAGER), 8L,
                correction("2026-12-17T08:30:00+05:30", null, "Mine")))
                .isInstanceOf(BusinessException.class).hasMessageContaining("own attendance");

        when(attendance.findById(9L)).thenReturn(Optional.of(
                row(9, 1, 30, TODAY, AttendanceStatus.CHECKED_IN, "2026-12-17T03:30:00", null)));
        when(memberships.findByGarage_IdAndUser_Id(1L, 30L)).thenReturn(Optional.empty());
        AttendanceResponse r = service.correct(principal(30, 1L, RoleCode.OWNER), 9L,
                correction("2026-12-17T08:30:00+05:30", null, "Owner fixing own"));
        assertThat(r.checkInAt()).isEqualTo(utc("2026-12-17T03:00:00"));
    }

    @Test
    void correctionTimesAreValidated() {
        when(attendance.findById(5L)).thenReturn(Optional.of(
                row(5, 1, 10, TODAY, AttendanceStatus.CHECKED_IN, "2026-12-17T03:30:00", null)));
        GarageUserPrincipal manager = principal(20, 1L, RoleCode.MANAGER);

        assertThatThrownBy(() -> service.correct(manager, 5L,
                correction("2026-12-17T09:00:00+05:30", "2026-12-17T08:00:00+05:30", "r")))
                .isInstanceOf(BusinessException.class).hasMessageContaining("before check-in");
        assertThatThrownBy(() -> service.correct(manager, 5L,
                correction("2026-12-16T09:00:00+05:30", null, "r")))
                .isInstanceOf(BusinessException.class).hasMessageContaining("attendance date");
        assertThatThrownBy(() -> service.correct(manager, 5L, correction(null, null, "r")))
                .isInstanceOf(BusinessException.class).hasMessageContaining("required");
        assertThatThrownBy(() -> service.correct(manager, 5L,
                correction("2026-12-17T09:00:00+05:30", null, "r")))
                .isInstanceOf(BusinessException.class).hasMessageContaining("does not change");
        verify(events, never()).save(any());
    }

    @Test
    void markingAbsentClearsTheTimes() {
        when(attendance.findById(5L)).thenReturn(Optional.of(
                row(5, 1, 10, TODAY, AttendanceStatus.CHECKED_IN, "2026-12-17T03:30:00", null)));
        AttendanceCorrectionRequest req = correction(null, null, "Checked in by mistake");
        req.setAbsent(true);

        AttendanceResponse r = service.correct(principal(20, 1L, RoleCode.MANAGER), 5L, req);

        assertThat(r.status()).isEqualTo("ABSENT");
        assertThat(r.checkInAt()).isNull();
        assertThat(lastEvent().getPreviousCheckInAt()).isEqualTo(utc("2026-12-17T03:30:00"));
    }

    @Test
    void recordingAMissingDayRefusesAnExistingRowAndAFutureDate() {
        AttendanceRecordRequest req = new AttendanceRecordRequest();
        req.setUserId(10L);
        req.setWorkDate(TODAY.plusDays(1));
        req.setCheckInAt(OffsetDateTime.parse("2026-12-18T09:00:00+05:30"));
        req.setReason("Forgot");
        GarageUserPrincipal manager = principal(20, 1L, RoleCode.MANAGER);

        assertThatThrownBy(() -> service.record(manager, req))
                .isInstanceOf(BusinessException.class).hasMessageContaining("future");

        req.setWorkDate(TODAY);
        req.setCheckInAt(OffsetDateTime.parse("2026-12-17T09:00:00+05:30"));
        when(attendance.findByGarageIdAndUserIdAndWorkDate(1L, 10L, TODAY)).thenReturn(Optional.of(
                row(5, 1, 10, TODAY, AttendanceStatus.CHECKED_IN, "2026-12-17T03:30:00", null)));
        assertThatThrownBy(() -> service.record(manager, req)).isInstanceOf(ConflictException.class);

        when(attendance.findByGarageIdAndUserIdAndWorkDate(1L, 10L, TODAY)).thenReturn(Optional.empty());
        AttendanceResponse r = service.record(manager, req);
        assertThat(r.source()).isEqualTo("MANAGER");
        assertThat(lastEvent().getReason()).isEqualTo("Forgot");
    }

    // ------------------------------------------------------------------ list

    @Test
    void aSingleDayListsRecordsAndTheMembersWithNothingRecorded() {
        when(attendance.findByGarageIdInAndWorkDateBetweenOrderByWorkDateDescIdDesc(List.of(1L), TODAY, TODAY))
                .thenReturn(List.of(row(5, 1, 10, TODAY, AttendanceStatus.CHECKED_IN, "2026-12-17T03:30:00", null)));
        when(workRead.findActiveMemberships(List.of(1L))).thenReturn(List.of(
                member(g1, ravi, GarageMembershipStatus.ACTIVE), member(g1, mgr, GarageMembershipStatus.ACTIVE)));
        when(workRead.findRoleCodes(any())).thenReturn(Map.of(20L, Set.of("MANAGER", "USER")));

        AttendanceListResponse r = service.list(principal(20, 1L, RoleCode.MANAGER), null, false, null, null, null,
                null);

        assertThat(r.from()).isEqualTo(TODAY);
        assertThat(r.records()).hasSize(1);
        assertThat(r.notRecorded()).singleElement().satisfies(n -> {
            assertThat(n.userId()).isEqualTo(20L);
            assertThat(n.roles()).containsExactly("MANAGER");
        });
    }

    @Test
    void aManagerCannotListAnotherGarage() {
        assertThatThrownBy(() -> service.list(principal(20, 1L, RoleCode.MANAGER), 2L, false, TODAY, null, null, null))
                .isInstanceOf(ResourceNotFoundException.class);
        verify(attendance, never()).findByGarageIdInAndWorkDateBetweenOrderByWorkDateDescIdDesc(any(), any(), any());
    }

    @Test
    void anInvertedRangeIsRefused() {
        assertThatThrownBy(() -> service.list(principal(20, 1L, RoleCode.MANAGER), null, false, null,
                TODAY, TODAY.minusDays(1), null))
                .isInstanceOf(BusinessException.class);
        verify(attendance, never()).findByGarageIdInAndWorkDateBetweenOrderByWorkDateDescIdDesc(any(), eq(TODAY), any());
    }
}
