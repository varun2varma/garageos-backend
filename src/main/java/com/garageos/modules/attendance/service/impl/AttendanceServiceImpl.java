package com.garageos.modules.attendance.service.impl;

import com.garageos.core.enums.attendance.AttendanceEventType;
import com.garageos.core.enums.attendance.AttendanceSource;
import com.garageos.core.enums.attendance.AttendanceStatus;
import com.garageos.core.enums.garagemembership.GarageMembershipStatus;
import com.garageos.core.enums.identity.RoleCode;
import com.garageos.core.exception.BusinessException;
import com.garageos.core.exception.ConflictException;
import com.garageos.core.exception.ResourceNotFoundException;
import com.garageos.modules.attendance.dto.request.AttendanceCorrectionRequest;
import com.garageos.modules.attendance.dto.request.AttendanceRecordRequest;
import com.garageos.modules.attendance.dto.request.AttendanceSelfRequest;
import com.garageos.modules.attendance.dto.response.AttendanceListResponse;
import com.garageos.modules.attendance.dto.response.AttendanceNotRecordedResponse;
import com.garageos.modules.attendance.dto.response.AttendanceResponse;
import com.garageos.modules.attendance.dto.response.AttendanceTodayResponse;
import com.garageos.modules.attendance.entity.EmployeeAttendance;
import com.garageos.modules.attendance.entity.EmployeeAttendanceEvent;
import com.garageos.modules.attendance.mapper.AttendanceMapper;
import com.garageos.modules.attendance.repository.EmployeeAttendanceEventRepository;
import com.garageos.modules.attendance.repository.EmployeeAttendanceRepository;
import com.garageos.modules.attendance.service.AttendanceService;
import com.garageos.modules.employee.repository.EmployeeWorkReadRepository;
import com.garageos.modules.employee.service.GarageDays;
import com.garageos.modules.employee.service.StaffGarageScopeResolver;
import com.garageos.modules.employee.service.StaffRoles;
import com.garageos.modules.garage.entity.Garage;
import com.garageos.modules.garagemembership.entity.GarageMembership;
import com.garageos.modules.garagemembership.repository.GarageMembershipRepository;
import com.garageos.modules.identity.repository.UserRepository;
import com.garageos.modules.identity.security.principal.GarageUserPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Attendance rules:
 * <ul>
 *   <li>Self check-in / check-out: any user with an ACTIVE membership in that garage; one row per garage, user and
 *       garage-local date; check-out needs an open check-in (today's, or yesterday's still-open row for an overnight
 *       shift).</li>
 *   <li>Corrections and missing-day records: OWNER / MANAGER of that garage (membership model), a reason is required
 *       and kept in the append-only event table with the values before and after. A manager cannot correct their own
 *       attendance; an owner can.</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class AttendanceServiceImpl implements AttendanceService {

    /** Clock skew allowed for a corrected time "in the future". */
    private static final Duration FUTURE_TOLERANCE = Duration.ofMinutes(5);

    private static final Duration MAX_SHIFT = Duration.ofHours(24);

    private static final long MAX_RANGE_DAYS = 92;

    private final EmployeeAttendanceRepository attendanceRepository;

    private final EmployeeAttendanceEventRepository eventRepository;

    private final GarageMembershipRepository membershipRepository;

    private final UserRepository userRepository;

    private final EmployeeWorkReadRepository workReadRepository;

    private final StaffGarageScopeResolver scopeResolver;

    private final GarageDays garageDays;

    // ------------------------------------------------------------------ self service

    @Override
    @Transactional
    public AttendanceResponse checkIn(GarageUserPrincipal principal, AttendanceSelfRequest request) {

        Long garageId = selfGarageId(principal, request);
        requireActiveMember(garageId, principal.getId());

        ZoneId zone = garageDays.zone(garageDays.load(List.of(garageId)).get(garageId));
        LocalDate today = garageDays.today(zone);

        Optional<EmployeeAttendance> existing =
                attendanceRepository.findByGarageIdAndUserIdAndWorkDate(garageId, principal.getId(), today);

        if (existing.isPresent()) {
            throw switch (existing.get().getStatus()) {
                case CHECKED_IN -> new ConflictException("You are already checked in.", "ATTENDANCE_ALREADY_CHECKED_IN");
                case CHECKED_OUT -> new ConflictException(
                        "You have already checked out today. Ask a manager to correct it if needed.",
                        "ATTENDANCE_ALREADY_CHECKED_OUT");
                case ABSENT -> new ConflictException(
                        "Today's attendance was set by a manager. Ask them to correct it.", "ATTENDANCE_SET_BY_MANAGER");
            };
        }

        LocalDateTime now = garageDays.now();

        EmployeeAttendance row = new EmployeeAttendance();
        row.setGarageId(garageId);
        row.setUserId(principal.getId());
        row.setWorkDate(today);
        row.setCheckInAt(now);
        row.setStatus(AttendanceStatus.CHECKED_IN);
        row.setSource(AttendanceSource.SELF);
        row.setNotes(trimToNull(request == null ? null : request.getNotes()));

        try {
            row = attendanceRepository.saveAndFlush(row);
        } catch (DataIntegrityViolationException e) {
            // A concurrent check-in for the same garage, user and date won the unique constraint.
            throw new ConflictException("You are already checked in.", "ATTENDANCE_ALREADY_CHECKED_IN");
        }

        appendEvent(row, AttendanceEventType.CHECK_IN, principal.getId(), null, null, null, null, now);

        return toResponses(List.of(row)).get(0);
    }

    @Override
    @Transactional
    public AttendanceResponse checkOut(GarageUserPrincipal principal, AttendanceSelfRequest request) {

        Long garageId = selfGarageId(principal, request);
        requireActiveMember(garageId, principal.getId());

        ZoneId zone = garageDays.zone(garageDays.load(List.of(garageId)).get(garageId));
        LocalDate today = garageDays.today(zone);

        Optional<EmployeeAttendance> todayRow =
                attendanceRepository.findByGarageIdAndUserIdAndWorkDate(garageId, principal.getId(), today);

        if (todayRow.isPresent() && todayRow.get().getStatus() == AttendanceStatus.CHECKED_OUT) {
            throw new ConflictException("You have already checked out today.", "ATTENDANCE_ALREADY_CHECKED_OUT");
        }

        EmployeeAttendance open = todayRow
                .filter(r -> r.getStatus() == AttendanceStatus.CHECKED_IN)
                .or(() -> attendanceRepository
                        .findByGarageIdAndUserIdAndWorkDate(garageId, principal.getId(), today.minusDays(1))
                        .filter(r -> r.getStatus() == AttendanceStatus.CHECKED_IN))
                .orElseThrow(() -> new BusinessException("You have not checked in today."));

        LocalDateTime now = garageDays.now();
        AttendanceStatus previousStatus = open.getStatus();
        LocalDateTime previousIn = open.getCheckInAt();

        open.setCheckOutAt(now.isBefore(open.getCheckInAt()) ? open.getCheckInAt() : now);
        open.setStatus(AttendanceStatus.CHECKED_OUT);
        String notes = trimToNull(request == null ? null : request.getNotes());
        if (notes != null) {
            open.setNotes(notes);
        }
        open = attendanceRepository.save(open);

        appendEvent(open, AttendanceEventType.CHECK_OUT, principal.getId(), null,
                previousStatus, previousIn, null, now);

        return toResponses(List.of(open)).get(0);
    }

    @Override
    @Transactional(readOnly = true)
    public AttendanceTodayResponse myToday(GarageUserPrincipal principal, Long requestedGarageId) {

        Long garageId = requestedGarageId != null ? requestedGarageId : principal.getGarageId();

        if (garageId == null || !isActiveMember(garageId, principal.getId())) {
            return new AttendanceTodayResponse(garageId, null, null, false, false, false, null);
        }

        Garage garage = garageDays.load(List.of(garageId)).get(garageId);
        LocalDate today = garageDays.today(garageDays.zone(garage));

        Optional<EmployeeAttendance> todayRow =
                attendanceRepository.findByGarageIdAndUserIdAndWorkDate(garageId, principal.getId(), today);

        EmployeeAttendance shown = todayRow.orElseGet(() -> attendanceRepository
                .findByGarageIdAndUserIdAndWorkDate(garageId, principal.getId(), today.minusDays(1))
                .filter(r -> r.getStatus() == AttendanceStatus.CHECKED_IN)
                .orElse(null));

        boolean canCheckIn = todayRow.isEmpty();
        boolean canCheckOut = shown != null && shown.getStatus() == AttendanceStatus.CHECKED_IN;

        return new AttendanceTodayResponse(
                garageId,
                garage == null ? null : garage.getGarageName(),
                today,
                true,
                canCheckIn,
                canCheckOut,
                shown == null ? null : toResponses(List.of(shown)).get(0));
    }

    // ------------------------------------------------------------------ owner / manager

    @Override
    @Transactional(readOnly = true)
    public AttendanceListResponse list(GarageUserPrincipal principal, Long garageId, boolean allGarages,
                                       LocalDate date, LocalDate from, LocalDate to, Long userId) {

        List<Long> garageIds = scopeResolver.resolve(principal, garageId, allGarages);
        Map<Long, Garage> garages = garageDays.load(garageIds);
        LocalDate today = garageDays.today(garageDays.zone(garages.get(garageIds.get(0))));

        LocalDate effectiveFrom = date != null ? date : (from != null ? from : (to != null ? to : today));
        LocalDate effectiveTo = date != null ? date : (to != null ? to : effectiveFrom);

        if (effectiveTo.isBefore(effectiveFrom)) {
            throw new BusinessException("Attendance date range is invalid: 'to' cannot be before 'from'.");
        }
        if (ChronoUnit.DAYS.between(effectiveFrom, effectiveTo) >= MAX_RANGE_DAYS) {
            throw new BusinessException("Attendance date range cannot be longer than " + MAX_RANGE_DAYS + " days.");
        }

        List<EmployeeAttendance> rows = userId == null
                ? attendanceRepository.findByGarageIdInAndWorkDateBetweenOrderByWorkDateDescIdDesc(
                        garageIds, effectiveFrom, effectiveTo)
                : attendanceRepository.findByGarageIdInAndUserIdAndWorkDateBetweenOrderByWorkDateDescIdDesc(
                        garageIds, userId, effectiveFrom, effectiveTo);

        List<AttendanceNotRecordedResponse> notRecorded = new ArrayList<>();

        if (effectiveFrom.equals(effectiveTo)) {

            Set<String> recorded = new HashSet<>();
            rows.forEach(r -> recorded.add(r.getGarageId() + ":" + r.getUserId()));

            List<GarageMembership> members = workReadRepository.findActiveMemberships(garageIds);
            Map<Long, Set<String>> roles = workReadRepository.findRoleCodes(
                    members.stream().map(m -> m.getUser().getId()).distinct().toList());

            for (GarageMembership m : members) {
                Long uid = m.getUser().getId();
                Long gid = m.getGarage().getId();
                if ((userId == null || userId.equals(uid)) && !recorded.contains(gid + ":" + uid)) {
                    notRecorded.add(new AttendanceNotRecordedResponse(
                            uid, StaffRoles.name(m.getUser()), StaffRoles.visible(roles.get(uid)),
                            gid, m.getGarage().getGarageName()));
                }
            }
            notRecorded.sort(Comparator.comparing(n -> n.employeeName().toLowerCase()));
        }

        return new AttendanceListResponse(garageIds, effectiveFrom, effectiveTo, toResponses(rows), notRecorded);
    }

    @Override
    @Transactional
    public AttendanceResponse correct(GarageUserPrincipal principal, Long attendanceId,
                                      AttendanceCorrectionRequest request) {

        EmployeeAttendance row = attendanceRepository.findById(attendanceId)
                .filter(r -> scopeResolver.isMember(principal, r.getGarageId()))
                .orElseThrow(() -> new ResourceNotFoundException("Attendance record not found."));

        requireNotSelf(principal, row.getUserId());

        ZoneId zone = garageDays.zone(garageDays.load(List.of(row.getGarageId())).get(row.getGarageId()));

        Corrected corrected = validate(row.getWorkDate(), zone,
                request.getCheckInAt(), request.getCheckOutAt(), Boolean.TRUE.equals(request.getAbsent()));

        String notes = trimToNull(request.getNotes());

        if (corrected.status() == row.getStatus()
                && Objects.equals(corrected.checkInAt(), row.getCheckInAt())
                && Objects.equals(corrected.checkOutAt(), row.getCheckOutAt())
                && (notes == null || notes.equals(row.getNotes()))) {
            throw new BusinessException("The correction does not change anything.");
        }

        AttendanceStatus previousStatus = row.getStatus();
        LocalDateTime previousIn = row.getCheckInAt();
        LocalDateTime previousOut = row.getCheckOutAt();

        row.setStatus(corrected.status());
        row.setCheckInAt(corrected.checkInAt());
        row.setCheckOutAt(corrected.checkOutAt());
        row.setSource(AttendanceSource.MANAGER);
        if (notes != null) {
            row.setNotes(notes);
        }
        row = attendanceRepository.save(row);

        appendEvent(row, AttendanceEventType.CORRECTION, principal.getId(), request.getReason().trim(),
                previousStatus, previousIn, previousOut, garageDays.now());

        return toResponses(List.of(row)).get(0);
    }

    @Override
    @Transactional
    public AttendanceResponse record(GarageUserPrincipal principal, AttendanceRecordRequest request) {

        Long garageId = scopeResolver.resolve(principal, request.getGarageId(), false).get(0);

        if (!isActiveMember(garageId, request.getUserId())) {
            throw new ResourceNotFoundException("Employee not found.");
        }

        requireNotSelf(principal, request.getUserId());

        ZoneId zone = garageDays.zone(garageDays.load(List.of(garageId)).get(garageId));

        if (request.getWorkDate().isAfter(garageDays.today(zone))) {
            throw new BusinessException("Attendance cannot be recorded for a future date.");
        }

        if (attendanceRepository.findByGarageIdAndUserIdAndWorkDate(
                garageId, request.getUserId(), request.getWorkDate()).isPresent()) {
            throw new ConflictException("Attendance for this day already exists. Correct it instead.",
                    "ATTENDANCE_EXISTS");
        }

        Corrected corrected = validate(request.getWorkDate(), zone,
                request.getCheckInAt(), request.getCheckOutAt(), Boolean.TRUE.equals(request.getAbsent()));

        EmployeeAttendance row = new EmployeeAttendance();
        row.setGarageId(garageId);
        row.setUserId(request.getUserId());
        row.setWorkDate(request.getWorkDate());
        row.setStatus(corrected.status());
        row.setCheckInAt(corrected.checkInAt());
        row.setCheckOutAt(corrected.checkOutAt());
        row.setSource(AttendanceSource.MANAGER);
        row.setNotes(trimToNull(request.getNotes()));

        try {
            row = attendanceRepository.saveAndFlush(row);
        } catch (DataIntegrityViolationException e) {
            throw new ConflictException("Attendance for this day already exists. Correct it instead.",
                    "ATTENDANCE_EXISTS");
        }

        appendEvent(row, AttendanceEventType.CORRECTION, principal.getId(), request.getReason().trim(),
                null, null, null, garageDays.now());

        return toResponses(List.of(row)).get(0);
    }

    // ------------------------------------------------------------------ shared

    @Override
    @Transactional(readOnly = true)
    public List<AttendanceResponse> toResponses(List<EmployeeAttendance> rows) {

        if (rows.isEmpty()) {
            return List.of();
        }

        Map<Long, String> userNames = new HashMap<>();
        userRepository.findAllById(rows.stream().map(EmployeeAttendance::getUserId).distinct().toList())
                .forEach(u -> userNames.put(u.getId(), StaffRoles.name(u)));

        Map<Long, Garage> garages = garageDays.load(rows.stream().map(EmployeeAttendance::getGarageId).distinct().toList());

        Map<Long, EmployeeAttendanceEvent> lastCorrection = new HashMap<>();
        eventRepository.findByAttendanceIdInAndEventTypeOrderByOccurredAtAsc(
                        rows.stream().map(EmployeeAttendance::getId).filter(Objects::nonNull).toList(),
                        AttendanceEventType.CORRECTION)
                .forEach(e -> lastCorrection.put(e.getAttendanceId(), e));

        return rows.stream()
                .map(r -> AttendanceMapper.toResponse(
                        r,
                        garages.get(r.getGarageId()) == null ? null : garages.get(r.getGarageId()).getGarageName(),
                        userNames.getOrDefault(r.getUserId(), "Employee #" + r.getUserId()),
                        lastCorrection.get(r.getId())))
                .toList();
    }

    /** The validated outcome of a correction / manual record. */
    record Corrected(AttendanceStatus status, LocalDateTime checkInAt, LocalDateTime checkOutAt) {
    }

    Corrected validate(LocalDate workDate, ZoneId zone, OffsetDateTime checkIn, OffsetDateTime checkOut,
                       boolean absent) {

        if (absent) {
            if (checkIn != null || checkOut != null) {
                throw new BusinessException("An absent day cannot have check-in or check-out times.");
            }
            return new Corrected(AttendanceStatus.ABSENT, null, null);
        }

        if (checkIn == null) {
            throw new BusinessException("Check-in time is required unless the employee is marked absent.");
        }

        LocalDateTime in = garageDays.toStored(checkIn);
        LocalDateTime out = garageDays.toStored(checkOut);
        LocalDateTime latest = garageDays.now().plus(FUTURE_TOLERANCE);

        if (!garageDays.localDate(in, zone).equals(workDate)) {
            throw new BusinessException("Check-in time must be on the attendance date.");
        }
        if (in.isAfter(latest) || (out != null && out.isAfter(latest))) {
            throw new BusinessException("Attendance times cannot be in the future.");
        }
        if (out != null) {
            if (out.isBefore(in)) {
                throw new BusinessException("Check-out time cannot be before check-in time.");
            }
            if (Duration.between(in, out).compareTo(MAX_SHIFT) > 0) {
                throw new BusinessException("A shift cannot be longer than 24 hours.");
            }
        }

        return new Corrected(out == null ? AttendanceStatus.CHECKED_IN : AttendanceStatus.CHECKED_OUT, in, out);
    }

    private void appendEvent(EmployeeAttendance row, AttendanceEventType type, Long recordedBy, String reason,
                             AttendanceStatus previousStatus, LocalDateTime previousIn, LocalDateTime previousOut,
                             LocalDateTime occurredAt) {

        EmployeeAttendanceEvent event = new EmployeeAttendanceEvent();
        event.setAttendanceId(row.getId());
        event.setGarageId(row.getGarageId());
        event.setUserId(row.getUserId());
        event.setEventType(type);
        event.setRecordedBy(recordedBy);
        event.setReason(reason);
        event.setPreviousStatus(previousStatus);
        event.setPreviousCheckInAt(previousIn);
        event.setPreviousCheckOutAt(previousOut);
        event.setNewStatus(row.getStatus());
        event.setNewCheckInAt(row.getCheckInAt());
        event.setNewCheckOutAt(row.getCheckOutAt());
        event.setOccurredAt(occurredAt);
        eventRepository.save(event);
    }

    private Long selfGarageId(GarageUserPrincipal principal, AttendanceSelfRequest request) {

        Long garageId = request != null && request.getGarageId() != null
                ? request.getGarageId()
                : principal.getGarageId();

        if (garageId == null) {
            throw new BusinessException("No garage context for this account.");
        }
        return garageId;
    }

    private boolean isActiveMember(Long garageId, Long userId) {
        return userId != null && membershipRepository.findByGarage_IdAndUser_Id(garageId, userId)
                .filter(m -> m.getStatus() == GarageMembershipStatus.ACTIVE)
                .isPresent();
    }

    private void requireActiveMember(Long garageId, Long userId) {
        if (!isActiveMember(garageId, userId)) {
            throw new BusinessException("Attendance is only for active members of this garage.");
        }
    }

    /** A manager never corrects their own attendance; the owner may. */
    private void requireNotSelf(GarageUserPrincipal principal, Long employeeUserId) {
        boolean owner = principal.getRoles() != null && principal.getRoles().contains(RoleCode.OWNER.name());
        if (!owner && Objects.equals(principal.getId(), employeeUserId)) {
            throw new BusinessException("You cannot correct your own attendance. Ask the garage owner.");
        }
    }

    private static String trimToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
