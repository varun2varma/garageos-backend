package com.garageos.modules.employee.service.impl;

import com.garageos.core.enums.attendance.AttendanceStatus;
import com.garageos.core.exception.BusinessException;
import com.garageos.core.exception.ResourceNotFoundException;
import com.garageos.modules.attendance.entity.EmployeeAttendance;
import com.garageos.modules.attendance.repository.EmployeeAttendanceRepository;
import com.garageos.modules.attendance.service.AttendanceService;
import com.garageos.modules.employee.dto.response.AssignmentWorkRowResponse;
import com.garageos.modules.employee.dto.response.EmployeeActiveWorkResponse;
import com.garageos.modules.employee.dto.response.EmployeeIdentityResponse;
import com.garageos.modules.employee.dto.response.EmployeeListItemResponse;
import com.garageos.modules.employee.dto.response.EmployeeListResponse;
import com.garageos.modules.employee.dto.response.EmployeeSummaryResponse;
import com.garageos.modules.employee.dto.response.EmployeeWorkSummaryResponse;
import com.garageos.modules.employee.dto.response.GarageRefResponse;
import com.garageos.modules.employee.dto.response.TripWorkRowResponse;
import com.garageos.modules.employee.dto.response.WorkMetricsResponse;
import com.garageos.modules.employee.dto.response.WorkingNowResponse;
import com.garageos.modules.employee.mapper.WorkRowMapper;
import com.garageos.modules.employee.repository.EmployeeWorkReadRepository;
import com.garageos.modules.employee.repository.EmployeeWorkReadRepository.TripWithGarage;
import com.garageos.modules.employee.service.EmployeeService;
import com.garageos.modules.employee.service.GarageDays;
import com.garageos.modules.employee.service.StaffGarageScopeResolver;
import com.garageos.modules.employee.service.StaffRoles;
import com.garageos.modules.employee.service.WorkMetricsCalculator;
import com.garageos.modules.employee.service.WorkStatuses;
import com.garageos.modules.garage.entity.Garage;
import com.garageos.modules.garagemembership.entity.GarageMembership;
import com.garageos.modules.identity.entity.User;
import com.garageos.modules.identity.security.principal.GarageUserPrincipal;
import com.garageos.modules.jobassignment.entity.JobAssignment;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;

/**
 * Employee Management Portal reads. Work comes only from job_assignments (assigned / accepted / started / completed
 * timestamps, estimated and stored actual hours) and navigation trips for drivers; presence from employee_attendance.
 * Every figure is per the definitions on the response records; nothing is ranked or scored.
 */
@Service
@RequiredArgsConstructor
public class EmployeeServiceImpl implements EmployeeService {

    private static final long MAX_PERIOD_DAYS = 366;

    private final EmployeeWorkReadRepository readRepository;

    private final EmployeeAttendanceRepository attendanceRepository;

    private final AttendanceService attendanceService;

    private final StaffGarageScopeResolver scopeResolver;

    private final GarageDays garageDays;

    /** Per-request garage context: names, zones and local "today". */
    private record Ctx(List<Long> garageIds, Map<Long, String> names, Map<Long, ZoneId> zones,
                       Map<Long, LocalDate> today) {

        LocalDate firstToday() {
            return today.get(garageIds.get(0));
        }
    }

    private Ctx context(GarageUserPrincipal principal, Long garageId, boolean allGarages) {

        List<Long> ids = scopeResolver.resolve(principal, garageId, allGarages);
        Map<Long, Garage> garages = garageDays.load(ids);
        Map<Long, String> names = new HashMap<>();
        Map<Long, ZoneId> zones = new HashMap<>();
        Map<Long, LocalDate> today = new HashMap<>();

        for (Long id : ids) {
            Garage g = garages.get(id);
            ZoneId zone = garageDays.zone(g);
            names.put(id, g == null ? null : g.getGarageName());
            zones.put(id, zone);
            today.put(id, garageDays.today(zone));
        }
        return new Ctx(ids, names, zones, today);
    }

    private static Map<Long, GarageDays.Window> windows(Ctx ctx, GarageDays days,
                                                        Function<Long, LocalDate> from, Function<Long, LocalDate> to) {
        Map<Long, GarageDays.Window> windows = new HashMap<>();
        for (Long id : ctx.garageIds()) {
            windows.put(id, days.window(ctx.zones().get(id), from.apply(id), to.apply(id)));
        }
        return windows;
    }

    private static GarageDays.Window span(Collection<GarageDays.Window> windows) {
        GarageDays.Window span = null;
        for (GarageDays.Window w : windows) {
            span = span == null ? w : span.union(w);
        }
        return span;
    }

    private static Long garageOf(JobAssignment a) {
        return a.getGarage() == null ? null : a.getGarage().getId();
    }

    private static Long userOf(JobAssignment a) {
        return a.getUser() == null ? null : a.getUser().getId();
    }

    // ------------------------------------------------------------------ summary

    @Override
    @Transactional(readOnly = true)
    public EmployeeSummaryResponse summary(GarageUserPrincipal principal, Long garageId, boolean allGarages) {

        Ctx ctx = context(principal, garageId, allGarages);
        List<Long> ids = ctx.garageIds();

        List<GarageMembership> members = readRepository.findActiveMemberships(ids);
        Set<Long> people = new HashSet<>();
        members.forEach(m -> people.add(m.getUser().getId()));
        Map<Long, Set<String>> roles = readRepository.findRoleCodes(people);

        Map<String, Long> byRole = new TreeMap<>();
        for (Long uid : people) {
            for (String role : StaffRoles.visible(roles.get(uid))) {
                byRole.merge(role, 1L, Long::sum);
            }
        }

        List<JobAssignment> open = readRepository.findOpenAssignments(ids, null);
        List<TripWithGarage> activeTrips = readRepository.findActiveTrips(ids, null);

        Map<Long, GarageDays.Window> todayWindows = windows(ctx, garageDays, ctx.today()::get, ctx.today()::get);
        GarageDays.Window span = span(todayWindows.values());

        long completedToday = readRepository.findAssignmentsTouching(ids, null, span.start(), span.end()).stream()
                .filter(a -> todayWindows.containsKey(garageOf(a))
                        && todayWindows.get(garageOf(a)).contains(a.getCompletedAt()))
                .count();

        long tripsCompletedToday = readRepository.findTripsTouching(ids, null, span.start(), span.end()).stream()
                .filter(t -> todayWindows.containsKey(t.garageId())
                        && todayWindows.get(t.garageId()).contains(t.trip().getCompletedAt()))
                .count();

        List<EmployeeAttendance> todayRows = todayAttendance(ctx, null);
        Set<Long> recorded = new HashSet<>();
        Set<Long> checkedIn = new HashSet<>();
        Set<Long> checkedInNow = new HashSet<>();
        for (EmployeeAttendance r : todayRows) {
            recorded.add(r.getUserId());
            if (r.getCheckInAt() != null) {
                checkedIn.add(r.getUserId());
            }
            if (r.getStatus() == AttendanceStatus.CHECKED_IN) {
                checkedInNow.add(r.getUserId());
            }
        }
        long notRecorded = people.stream().filter(uid -> !recorded.contains(uid)).count();

        List<WorkingNowResponse> workingNow = workingNow(open, activeTrips, roles);

        Set<Long> inProgressJobs = new HashSet<>();
        open.stream()
                .filter(a -> WorkStatuses.WORKING_ASSIGNMENT.contains(a.getStatus()) && a.getJobCard() != null)
                .forEach(a -> inProgressJobs.add(a.getJobCard().getId()));

        return new EmployeeSummaryResponse(
                ids,
                ctx.firstToday(),
                people.size(),
                byRole,
                open.size(),
                inProgressJobs.size(),
                workingNow.size(),
                completedToday,
                tripsCompletedToday,
                checkedIn.size(),
                checkedInNow.size(),
                notRecorded,
                workingNow);
    }

    /** One entry per person with started, unfinished work: their most recently started assignment or trip. */
    private List<WorkingNowResponse> workingNow(List<JobAssignment> open, List<TripWithGarage> activeTrips,
                                                Map<Long, Set<String>> knownRoles) {

        Map<Long, WorkingNowResponse> byUser = new LinkedHashMap<>();
        Map<Long, User> users = new HashMap<>();

        for (JobAssignment a : open) {
            if (!WorkStatuses.WORKING_ASSIGNMENT.contains(a.getStatus()) || userOf(a) == null) {
                continue;
            }
            users.put(userOf(a), a.getUser());
            WorkingNowResponse candidate = new WorkingNowResponse(
                    userOf(a), null, null, garageOf(a),
                    a.getJobCard() == null ? null : a.getJobCard().getId(),
                    a.getJobCard() == null ? null : a.getJobCard().getJobCardNumber(),
                    a.getJobCard() == null || a.getJobCard().getVehicle() == null
                            ? null : a.getJobCard().getVehicle().getRegistrationNumber(),
                    null, null, a.getStartedAt());
            byUser.merge(userOf(a), candidate, EmployeeServiceImpl::later);
        }

        for (TripWithGarage tg : activeTrips) {
            if (!WorkStatuses.WORKING_TRIP.contains(tg.trip().getStatus())) {
                continue;
            }
            Long uid = tg.trip().getDriverId();
            WorkingNowResponse candidate = new WorkingNowResponse(
                    uid, null, null, tg.garageId(), null, null, null,
                    tg.trip().getId(), tg.trip().getTripType() == null ? null : tg.trip().getTripType().name(),
                    tg.trip().getStartedAt());
            byUser.merge(uid, candidate, EmployeeServiceImpl::later);
        }

        if (byUser.isEmpty()) {
            return List.of();
        }

        // Names for drivers who only appear through a trip.
        Map<Long, Set<String>> roles = new HashMap<>(knownRoles);
        List<Long> missingRoles = byUser.keySet().stream().filter(uid -> !roles.containsKey(uid)).toList();
        roles.putAll(readRepository.findRoleCodes(missingRoles));
        Map<Long, String> memberNames = readRepository.findActiveMemberships(
                        byUser.values().stream().map(WorkingNowResponse::garageId).distinct().toList())
                .stream()
                .collect(HashMap::new, (m, gm) -> m.put(gm.getUser().getId(), StaffRoles.name(gm.getUser())),
                        HashMap::putAll);

        return byUser.values().stream()
                .map(w -> new WorkingNowResponse(
                        w.userId(),
                        users.containsKey(w.userId()) ? StaffRoles.name(users.get(w.userId()))
                                : memberNames.getOrDefault(w.userId(), "Employee #" + w.userId()),
                        StaffRoles.visible(roles.get(w.userId())),
                        w.garageId(), w.jobCardId(), w.jobCardNumber(), w.vehicleRegistration(),
                        w.tripId(), w.tripType(), w.startedAt()))
                .sorted(Comparator.comparing(WorkingNowResponse::name, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    private static WorkingNowResponse later(WorkingNowResponse a, WorkingNowResponse b) {
        if (a.startedAt() == null) {
            return b;
        }
        if (b.startedAt() == null) {
            return a;
        }
        return b.startedAt().isAfter(a.startedAt()) ? b : a;
    }

    private List<EmployeeAttendance> todayAttendance(Ctx ctx, Long userId) {

        LocalDate min = ctx.today().values().stream().min(Comparator.naturalOrder()).orElseThrow();
        LocalDate max = ctx.today().values().stream().max(Comparator.naturalOrder()).orElseThrow();

        List<EmployeeAttendance> rows = userId == null
                ? attendanceRepository.findByGarageIdInAndWorkDateBetweenOrderByWorkDateDescIdDesc(
                        ctx.garageIds(), min, max)
                : attendanceRepository.findByGarageIdInAndUserIdAndWorkDateBetweenOrderByWorkDateDescIdDesc(
                        ctx.garageIds(), userId, min, max);

        return rows.stream().filter(r -> r.getWorkDate().equals(ctx.today().get(r.getGarageId()))).toList();
    }

    // ------------------------------------------------------------------ list

    private record Period(LocalDate from, LocalDate to) {
    }

    private static Period period(Ctx ctx, LocalDate from, LocalDate to) {

        LocalDate effectiveTo = to != null ? to : ctx.firstToday();
        LocalDate effectiveFrom = from != null ? from : effectiveTo.minusDays(6);

        if (effectiveTo.isBefore(effectiveFrom)) {
            throw new BusinessException("Date range is invalid: 'to' cannot be before 'from'.");
        }
        if (ChronoUnit.DAYS.between(effectiveFrom, effectiveTo) >= MAX_PERIOD_DAYS) {
            throw new BusinessException("Date range cannot be longer than " + MAX_PERIOD_DAYS + " days.");
        }
        return new Period(effectiveFrom, effectiveTo);
    }

    @Override
    @Transactional(readOnly = true)
    public EmployeeListResponse list(GarageUserPrincipal principal, Long garageId, boolean allGarages,
                                     LocalDate from, LocalDate to, String role) {

        Ctx ctx = context(principal, garageId, allGarages);
        Period period = period(ctx, from, to);
        List<Long> ids = ctx.garageIds();

        List<GarageMembership> members = readRepository.findActiveMemberships(ids);
        Map<Long, List<GarageMembership>> membershipsByUser = new LinkedHashMap<>();
        members.forEach(m -> membershipsByUser.computeIfAbsent(m.getUser().getId(), k -> new ArrayList<>()).add(m));
        Map<Long, Set<String>> roles = readRepository.findRoleCodes(membershipsByUser.keySet());

        Map<Long, GarageDays.Window> windows = windows(ctx, garageDays, g -> period.from(), g -> period.to());
        GarageDays.Window span = span(windows.values());

        Map<Long, List<JobAssignment>> openByUser = groupAssignments(readRepository.findOpenAssignments(ids, null));
        Map<Long, List<TripWithGarage>> activeTripsByUser = groupTrips(readRepository.findActiveTrips(ids, null));
        Map<Long, List<JobAssignment>> periodByUser = groupAssignments(
                readRepository.findAssignmentsTouching(ids, null, span.start(), span.end()));
        Map<Long, List<TripWithGarage>> periodTripsByUser = groupTrips(
                readRepository.findTripsTouching(ids, null, span.start(), span.end()));
        Map<Long, List<EmployeeAttendance>> todayByUser = new HashMap<>();
        todayAttendance(ctx, null).forEach(r ->
                todayByUser.computeIfAbsent(r.getUserId(), k -> new ArrayList<>()).add(r));

        String roleFilter = role == null || role.isBlank() ? null : role.trim().toUpperCase();
        List<EmployeeListItemResponse> items = new ArrayList<>();

        for (Map.Entry<Long, List<GarageMembership>> e : membershipsByUser.entrySet()) {

            Long uid = e.getKey();
            List<String> visibleRoles = StaffRoles.visible(roles.get(uid));
            if (roleFilter != null && !visibleRoles.contains(roleFilter)) {
                continue;
            }

            List<JobAssignment> open = openByUser.getOrDefault(uid, List.of());
            List<TripWithGarage> trips = activeTripsByUser.getOrDefault(uid, List.of());
            int working = (int) open.stream()
                    .filter(a -> WorkStatuses.WORKING_ASSIGNMENT.contains(a.getStatus())).count();
            boolean drivingNow = trips.stream()
                    .anyMatch(t -> WorkStatuses.WORKING_TRIP.contains(t.trip().getStatus()));

            String workStatus = working > 0 || drivingNow ? "WORKING"
                    : (!open.isEmpty() || !trips.isEmpty() ? "ASSIGNED" : "NO_OPEN_WORK");

            Attendance attendance = attendanceOf(todayByUser.getOrDefault(uid, List.of()));

            WorkMetricsResponse metrics = WorkMetricsCalculator.compute(
                    periodByUser.getOrDefault(uid, List.of()),
                    periodTripsByUser.getOrDefault(uid, List.of()),
                    windows::get);

            GarageMembership first = e.getValue().get(0);

            items.add(new EmployeeListItemResponse(
                    uid,
                    StaffRoles.name(first.getUser()),
                    first.getEmployeeCode(),
                    visibleRoles,
                    garageRefs(e.getValue()),
                    workStatus,
                    open.size(),
                    working,
                    trips.size(),
                    attendance.status(),
                    attendance.checkedInAt(),
                    attendance.checkedOutAt(),
                    metrics));
        }

        items.sort(Comparator.comparing(EmployeeListItemResponse::name, String.CASE_INSENSITIVE_ORDER));

        return new EmployeeListResponse(ids, period.from(), period.to(), items);
    }

    private record Attendance(String status, LocalDateTime checkedInAt, LocalDateTime checkedOutAt) {
    }

    /** Today's state across the garages in scope: in > out > absent > not recorded. */
    private static Attendance attendanceOf(List<EmployeeAttendance> rows) {

        if (rows.isEmpty()) {
            return new Attendance("NOT_RECORDED", null, null);
        }

        LocalDateTime firstIn = rows.stream().map(EmployeeAttendance::getCheckInAt).filter(Objects::nonNull)
                .min(Comparator.naturalOrder()).orElse(null);

        if (rows.stream().anyMatch(r -> r.getStatus() == AttendanceStatus.CHECKED_IN)) {
            return new Attendance("CHECKED_IN", firstIn, null);
        }
        if (rows.stream().anyMatch(r -> r.getStatus() == AttendanceStatus.CHECKED_OUT)) {
            LocalDateTime lastOut = rows.stream().map(EmployeeAttendance::getCheckOutAt).filter(Objects::nonNull)
                    .max(Comparator.naturalOrder()).orElse(null);
            return new Attendance("CHECKED_OUT", firstIn, lastOut);
        }
        return new Attendance("ABSENT", null, null);
    }

    private static Map<Long, List<JobAssignment>> groupAssignments(List<JobAssignment> assignments) {
        Map<Long, List<JobAssignment>> map = new HashMap<>();
        assignments.stream().filter(a -> userOf(a) != null)
                .forEach(a -> map.computeIfAbsent(userOf(a), k -> new ArrayList<>()).add(a));
        return map;
    }

    private static Map<Long, List<TripWithGarage>> groupTrips(List<TripWithGarage> trips) {
        Map<Long, List<TripWithGarage>> map = new HashMap<>();
        trips.stream().filter(t -> t.trip().getDriverId() != null)
                .forEach(t -> map.computeIfAbsent(t.trip().getDriverId(), k -> new ArrayList<>()).add(t));
        return map;
    }

    private static List<GarageRefResponse> garageRefs(List<GarageMembership> memberships) {
        return memberships.stream()
                .map(m -> new GarageRefResponse(m.getGarage().getId(), m.getGarage().getGarageName(),
                        m.getGarage().getGarageCode(), m.getEmployeeCode()))
                .toList();
    }

    // ------------------------------------------------------------------ one employee

    private EmployeeIdentityResponse identity(Ctx ctx, Long userId) {

        List<GarageMembership> memberships = readRepository.findActiveMemberships(ctx.garageIds()).stream()
                .filter(m -> userId.equals(m.getUser().getId()))
                .toList();

        if (memberships.isEmpty()) {
            throw new ResourceNotFoundException("Employee not found.");
        }

        User user = memberships.get(0).getUser();

        return new EmployeeIdentityResponse(
                userId,
                StaffRoles.name(user),
                user.getMobile(),
                StaffRoles.visible(readRepository.findRoleCodes(List.of(userId)).get(userId)),
                garageRefs(memberships));
    }

    @Override
    @Transactional(readOnly = true)
    public EmployeeWorkSummaryResponse workSummary(GarageUserPrincipal principal, Long userId, Long garageId,
                                                   boolean allGarages, LocalDate from, LocalDate to) {

        Ctx ctx = context(principal, garageId, allGarages);
        EmployeeIdentityResponse employee = identity(ctx, userId);
        Period period = period(ctx, from, to);
        List<Long> ids = ctx.garageIds();

        Map<Long, GarageDays.Window> windows = windows(ctx, garageDays, g -> period.from(), g -> period.to());
        GarageDays.Window span = span(windows.values());

        List<JobAssignment> assignments = readRepository.findAssignmentsTouching(ids, userId, span.start(), span.end())
                .stream()
                .filter(a -> touches(windows.get(garageOf(a)), a.getAssignedAt(), a.getAcceptedAt(), a.getCompletedAt()))
                .toList();
        List<TripWithGarage> trips = readRepository.findTripsTouching(ids, userId, span.start(), span.end())
                .stream()
                .filter(t -> touches(windows.get(t.garageId()), t.trip().getCreatedAt(), t.trip().getCompletedAt()))
                .toList();

        LocalDateTime now = garageDays.now();

        List<AssignmentWorkRowResponse> rows = assignments.stream()
                .map(a -> WorkRowMapper.toRow(a, ctx.names(), now)).toList();
        List<TripWorkRowResponse> tripRows = trips.stream()
                .map(t -> WorkRowMapper.toRow(t, ctx.names(), now)).toList();

        List<EmployeeAttendance> attendance =
                attendanceRepository.findByGarageIdInAndUserIdAndWorkDateBetweenOrderByWorkDateDescIdDesc(
                        ids, userId, period.from(), period.to());

        return new EmployeeWorkSummaryResponse(
                employee,
                ids,
                period.from(),
                period.to(),
                WorkMetricsCalculator.compute(assignments, trips, windows::get),
                rows,
                tripRows,
                attendanceService.toResponses(attendance));
    }

    private static boolean touches(GarageDays.Window w, LocalDateTime... times) {
        if (w == null) {
            return false;
        }
        for (LocalDateTime t : times) {
            if (w.contains(t)) {
                return true;
            }
        }
        return false;
    }

    @Override
    @Transactional(readOnly = true)
    public EmployeeActiveWorkResponse activeWork(GarageUserPrincipal principal, Long userId, Long garageId,
                                                 boolean allGarages) {

        Ctx ctx = context(principal, garageId, allGarages);
        EmployeeIdentityResponse employee = identity(ctx, userId);
        LocalDateTime now = garageDays.now();

        List<AssignmentWorkRowResponse> assignments = readRepository.findOpenAssignments(ctx.garageIds(), userId)
                .stream().map(a -> WorkRowMapper.toRow(a, ctx.names(), now)).toList();
        List<TripWorkRowResponse> trips = readRepository.findActiveTrips(ctx.garageIds(), userId)
                .stream().map(t -> WorkRowMapper.toRow(t, ctx.names(), now)).toList();

        return new EmployeeActiveWorkResponse(
                employee,
                assignments,
                trips,
                attendanceService.toResponses(todayAttendance(ctx, userId)));
    }
}
