package com.garageos.modules.employee.service;

import com.garageos.core.enums.JobAssignmentStatus;
import com.garageos.core.enums.attendance.AttendanceSource;
import com.garageos.core.enums.attendance.AttendanceStatus;
import com.garageos.core.enums.garagemembership.GarageMembershipStatus;
import com.garageos.core.enums.identity.RoleCode;
import com.garageos.core.enums.navigation.TripStatus;
import com.garageos.core.enums.navigation.TripType;
import com.garageos.core.exception.ResourceNotFoundException;
import com.garageos.core.security.GarageScope;
import com.garageos.modules.attendance.entity.EmployeeAttendance;
import com.garageos.modules.attendance.repository.EmployeeAttendanceRepository;
import com.garageos.modules.attendance.service.AttendanceService;
import com.garageos.modules.employee.dto.response.EmployeeListItemResponse;
import com.garageos.modules.employee.dto.response.EmployeeListResponse;
import com.garageos.modules.employee.dto.response.EmployeeSummaryResponse;
import com.garageos.modules.employee.dto.response.EmployeeWorkSummaryResponse;
import com.garageos.modules.employee.repository.EmployeeWorkReadRepository;
import com.garageos.modules.employee.repository.EmployeeWorkReadRepository.TripWithGarage;
import com.garageos.modules.employee.service.impl.EmployeeServiceImpl;
import com.garageos.modules.garage.entity.Garage;
import com.garageos.modules.garage.repository.GarageRepository;
import com.garageos.modules.identity.entity.User;
import com.garageos.modules.identity.security.principal.GarageUserPrincipal;
import com.garageos.modules.jobassignment.entity.JobAssignment;
import com.garageos.modules.navigation.entity.NavigationTrip;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.garageos.modules.employee.service.EmpTestData.CLOCK;
import static com.garageos.modules.employee.service.EmpTestData.assignment;
import static com.garageos.modules.employee.service.EmpTestData.garage;
import static com.garageos.modules.employee.service.EmpTestData.member;
import static com.garageos.modules.employee.service.EmpTestData.principal;
import static com.garageos.modules.employee.service.EmpTestData.user;
import static com.garageos.modules.employee.service.EmpTestData.utc;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyIterable;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class EmployeeServiceTest {

    @Mock private EmployeeWorkReadRepository read;
    @Mock private EmployeeAttendanceRepository attendance;
    @Mock private AttendanceService attendanceService;
    @Mock private GarageScope garageScope;
    @Mock private GarageRepository garages;

    private EmployeeService service;

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 17);

    private final Garage g1 = garage(1, "Varun Motors");
    private final Garage g2 = garage(2, "Varun Motors West");
    private final User ravi = user(10, "Ravi", "Kumar");      // TECHNICIAN
    private final User anil = user(11, "Anil", "Reddy");      // TECHNICIAN + DRIVER (counted once)
    private final User meena = user(20, "Meena", "Rao");      // MANAGER

    private final GarageUserPrincipal manager = principal(20, 1L, RoleCode.MANAGER);

    @BeforeEach
    void setUp() {
        service = new EmployeeServiceImpl(read, attendance, attendanceService,
                new StaffGarageScopeResolver(garageScope), new GarageDays(garages, CLOCK));

        when(garages.findAllById(anyIterable())).thenReturn(List.of(g1, g2));
        when(garageScope.allowedGarageIds(any())).thenReturn(Set.of(1L));
        when(read.findActiveMemberships(any())).thenReturn(List.of(
                member(g1, ravi, GarageMembershipStatus.ACTIVE),
                member(g1, anil, GarageMembershipStatus.ACTIVE),
                member(g1, meena, GarageMembershipStatus.ACTIVE)));
        when(read.findRoleCodes(any())).thenReturn(Map.of(
                10L, Set.of("TECHNICIAN", "USER"),
                11L, Set.of("TECHNICIAN", "DRIVER", "USER"),
                20L, Set.of("MANAGER", "USER")));
        when(read.findOpenAssignments(any(), any())).thenReturn(List.of());
        when(read.findActiveTrips(any(), any())).thenReturn(List.of());
        when(read.findAssignmentsTouching(any(), any(), any(), any())).thenReturn(List.of());
        when(read.findTripsTouching(any(), any(), any(), any())).thenReturn(List.of());
        when(attendance.findByGarageIdInAndWorkDateBetweenOrderByWorkDateDescIdDesc(any(), any(), any()))
                .thenReturn(List.of());
        when(attendanceService.toResponses(any())).thenReturn(List.of());
    }

    private static EmployeeAttendance checkedIn(long userId) {
        EmployeeAttendance a = new EmployeeAttendance();
        ReflectionTestUtils.setField(a, "id", 100 + userId);
        a.setGarageId(1L);
        a.setUserId(userId);
        a.setWorkDate(TODAY);
        a.setStatus(AttendanceStatus.CHECKED_IN);
        a.setSource(AttendanceSource.SELF);
        a.setCheckInAt(utc("2026-12-17T03:32:00"));
        return a;
    }

    private static TripWithGarage trip(long id, long driverId, TripStatus status, String started) {
        NavigationTrip t = NavigationTrip.builder()
                .id(id).driverId(driverId).status(status).tripType(TripType.PICKUP)
                .createdAt(utc("2026-12-17T02:00:00"))
                .startedAt(started == null ? null : utc(started))
                .build();
        return new TripWithGarage(t, 1L);
    }

    @Test
    void summaryCountsAPersonOnceButUnderEveryRole() {
        JobAssignment working = assignment(1, g1, ravi, JobAssignmentStatus.IN_PROGRESS,
                utc("2026-12-17T02:00:00"), utc("2026-12-17T02:10:00"), utc("2026-12-17T02:40:00"), null, 2.0, null);
        JobAssignment waiting = assignment(2, g1, anil, JobAssignmentStatus.ASSIGNED,
                utc("2026-12-17T03:00:00"), null, null, null, 1.0, null);
        when(read.findOpenAssignments(eq(List.of(1L)), isNull())).thenReturn(List.of(working, waiting));
        when(read.findActiveTrips(eq(List.of(1L)), isNull()))
                .thenReturn(List.of(trip(7, 11, TripStatus.IN_PROGRESS, "2026-12-17T03:10:00")));
        // Completed 03:00 UTC on 17 Dec (today in IST) and 17:00 UTC on 16 Dec (22:30 IST, yesterday).
        when(read.findAssignmentsTouching(any(), isNull(), any(), any())).thenReturn(List.of(
                assignment(3, g1, ravi, JobAssignmentStatus.COMPLETED, utc("2026-12-16T10:00:00"), null,
                        utc("2026-12-17T01:00:00"), utc("2026-12-17T03:00:00"), 1.5, null),
                assignment(4, g1, ravi, JobAssignmentStatus.COMPLETED, utc("2026-12-16T10:00:00"), null,
                        utc("2026-12-16T15:00:00"), utc("2026-12-16T17:00:00"), 1.5, null)));
        when(attendance.findByGarageIdInAndWorkDateBetweenOrderByWorkDateDescIdDesc(List.of(1L), TODAY, TODAY))
                .thenReturn(List.of(checkedIn(10)));

        EmployeeSummaryResponse s = service.summary(manager, null, false);

        assertThat(s.garageIds()).containsExactly(1L);
        assertThat(s.date()).isEqualTo(TODAY);
        assertThat(s.headcount()).isEqualTo(3);
        assertThat(s.byRole()).containsEntry("TECHNICIAN", 2L).containsEntry("DRIVER", 1L)
                .containsEntry("MANAGER", 1L).doesNotContainKey("USER");
        assertThat(s.activeAssignments()).isEqualTo(2);
        assertThat(s.inProgressJobs()).isEqualTo(1);
        assertThat(s.workingNow()).isEqualTo(2);
        assertThat(s.completedToday()).isEqualTo(1);
        assertThat(s.checkedInToday()).isEqualTo(1);
        assertThat(s.checkedInNow()).isEqualTo(1);
        assertThat(s.attendanceNotRecordedToday()).isEqualTo(2);
        assertThat(s.workingNowPeople()).extracting(w -> w.name()).containsExactly("Anil Reddy", "Ravi Kumar");
        assertThat(s.workingNowPeople().get(0).tripId()).isEqualTo(7L);
        assertThat(s.workingNowPeople().get(1).jobCardNumber()).isEqualTo("JC-501");
        assertThat(s.workingNowPeople().get(1).vehicleRegistration()).isEqualTo("TS09AB1");
    }

    @Test
    void listGivesStatusAttendanceAndHonestPeriodMetricsInNameOrder() {
        JobAssignment working = assignment(1, g1, ravi, JobAssignmentStatus.IN_PROGRESS,
                utc("2026-12-17T02:00:00"), utc("2026-12-17T02:10:00"), utc("2026-12-17T02:40:00"), null, 2.0, null);
        JobAssignment done = assignment(3, g1, ravi, JobAssignmentStatus.COMPLETED, utc("2026-12-15T10:00:00"),
                utc("2026-12-15T10:30:00"), utc("2026-12-15T11:00:00"), utc("2026-12-15T13:30:00"), 2.0, null);
        when(read.findOpenAssignments(eq(List.of(1L)), isNull())).thenReturn(List.of(working));
        when(read.findAssignmentsTouching(any(), isNull(), any(), any())).thenReturn(List.of(working, done));
        when(attendance.findByGarageIdInAndWorkDateBetweenOrderByWorkDateDescIdDesc(List.of(1L), TODAY, TODAY))
                .thenReturn(List.of(checkedIn(10)));

        EmployeeListResponse list = service.list(manager, null, false, null, null, null);

        assertThat(list.from()).isEqualTo(TODAY.minusDays(6));
        assertThat(list.to()).isEqualTo(TODAY);
        assertThat(list.employees()).extracting(EmployeeListItemResponse::name)
                .containsExactly("Anil Reddy", "Meena Rao", "Ravi Kumar");

        EmployeeListItemResponse r = list.employees().get(2);
        assertThat(r.workStatus()).isEqualTo("WORKING");
        assertThat(r.attendanceToday()).isEqualTo("CHECKED_IN");
        assertThat(r.roles()).containsExactly("TECHNICIAN");
        assertThat(r.period().assignedCount()).isEqualTo(2);
        assertThat(r.period().acceptedCount()).isEqualTo(2);
        assertThat(r.period().completedCount()).isEqualTo(1);
        assertThat(r.period().estimatedHoursCompleted()).isEqualTo(2.0);
        assertThat(r.period().elapsedHoursCompleted()).isEqualTo(2.5);
        assertThat(r.period().actualHoursRecorded()).as("not recorded, never 0").isNull();
        assertThat(r.period().completedWithActualRecorded()).isZero();
        assertThat(r.period().comparableCount()).isEqualTo(1);
        assertThat(r.period().averageAcceptanceDelayMinutes()).isEqualTo(20L);

        EmployeeListItemResponse anilRow = list.employees().get(0);
        assertThat(anilRow.workStatus()).isEqualTo("NO_OPEN_WORK");
        assertThat(anilRow.attendanceToday()).isEqualTo("NOT_RECORDED");
        assertThat(anilRow.period().estimatedHoursCompleted()).isNull();
        assertThat(anilRow.period().averageAcceptanceDelayMinutes()).isNull();
    }

    @Test
    void listFiltersByRole() {
        EmployeeListResponse list = service.list(manager, null, false, null, null, "driver");
        assertThat(list.employees()).extracting(EmployeeListItemResponse::userId).containsExactly(11L);
    }

    @Test
    void aManagerCannotReachAnotherGarageEvenWithAllGarages() {
        assertThatThrownBy(() -> service.summary(manager, 2L, false)).isInstanceOf(ResourceNotFoundException.class);

        service.summary(manager, null, true);
        verify(read).findActiveMemberships(List.of(1L));
        verify(read, never()).findActiveMemberships(List.of(1L, 2L));
    }

    @Test
    void anOwnerSeesAllActiveGaragesWithAllGarages() {
        GarageUserPrincipal owner = principal(30, 1L, RoleCode.OWNER);
        when(garageScope.allowedGarageIds(owner)).thenReturn(Set.of(1L, 2L));

        EmployeeSummaryResponse s = service.summary(owner, null, true);

        assertThat(s.garageIds()).containsExactly(1L, 2L);
        verify(read).findActiveMemberships(List.of(1L, 2L));
    }

    @Test
    void workSummaryOfSomeoneOutsideTheGarageIsNotFound() {
        assertThatThrownBy(() -> service.workSummary(manager, 99L, null, false, null, null))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void workSummaryListsAssignmentsWithEstimateElapsedAndNoInventedActual() {
        JobAssignment working = assignment(1, g1, ravi, JobAssignmentStatus.IN_PROGRESS,
                utc("2026-12-17T02:00:00"), utc("2026-12-17T02:10:00"), utc("2026-12-17T02:40:00"), null, 2.0, null);
        JobAssignment done = assignment(3, g1, ravi, JobAssignmentStatus.COMPLETED, utc("2026-12-15T10:00:00"),
                utc("2026-12-15T10:30:00"), utc("2026-12-15T11:00:00"), utc("2026-12-15T13:30:00"), null, 3.0);
        when(read.findAssignmentsTouching(eq(List.of(1L)), eq(10L), any(), any())).thenReturn(List.of(working, done));

        EmployeeWorkSummaryResponse w = service.workSummary(manager, 10L, null, false,
                TODAY.minusDays(29), TODAY);

        assertThat(w.employee().name()).isEqualTo("Ravi Kumar");
        assertThat(w.employee().mobile()).isEqualTo("9848000010");
        assertThat(w.employee().garages()).singleElement().satisfies(g -> assertThat(g.employeeCode()).isEqualTo("G1-EMP10"));
        assertThat(w.assignments()).hasSize(2);

        var inProgress = w.assignments().get(0);
        assertThat(inProgress.elapsedHours()).isNull();
        assertThat(inProgress.elapsedSoFarMinutes()).isEqualTo(80L);
        assertThat(inProgress.acceptanceDelayMinutes()).isEqualTo(10L);
        assertThat(inProgress.actualHours()).isNull();

        var completed = w.assignments().get(1);
        assertThat(completed.estimatedHours()).isNull();
        assertThat(completed.actualHours()).isEqualTo(3.0);
        assertThat(completed.elapsedHours()).isEqualTo(2.5);
        assertThat(completed.elapsedSoFarMinutes()).isNull();

        assertThat(w.metrics().estimatedHoursCompleted()).isNull();
        assertThat(w.metrics().comparableCount()).isZero();
        assertThat(w.metrics().actualHoursRecorded()).isEqualTo(3.0);
        verify(attendance).findByGarageIdInAndUserIdAndWorkDateBetweenOrderByWorkDateDescIdDesc(
                List.of(1L), 10L, TODAY.minusDays(29), TODAY);
    }
}
