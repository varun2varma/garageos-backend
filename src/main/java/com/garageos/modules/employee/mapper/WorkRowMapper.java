package com.garageos.modules.employee.mapper;

import com.garageos.core.util.ActualDuration;
import com.garageos.modules.employee.dto.response.AssignmentWorkRowResponse;
import com.garageos.modules.employee.dto.response.TripWorkRowResponse;
import com.garageos.modules.employee.repository.EmployeeWorkReadRepository.TripWithGarage;
import com.garageos.modules.jobassignment.entity.JobAssignment;
import com.garageos.modules.jobcard.entity.JobCard;
import com.garageos.modules.navigation.entity.NavigationTrip;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Map;

/**
 * Entity -> row conversion for the people portal (hand-written: the rows combine several entities and the current
 * time, which a MapStruct interface would only obscure). Never invents a figure: a missing timestamp gives null.
 */
public final class WorkRowMapper {

    private WorkRowMapper() {
    }

    public static AssignmentWorkRowResponse toRow(JobAssignment a, Map<Long, String> garageNames, LocalDateTime now) {

        Long garageId = a.getGarage() == null ? null : a.getGarage().getId();
        JobCard jc = a.getJobCard();
        boolean finished = a.getCompletedAt() != null;

        return new AssignmentWorkRowResponse(
                a.getId(),
                garageId,
                garageNames.get(garageId),
                jc == null ? null : jc.getId(),
                jc == null ? null : jc.getJobCardNumber(),
                jc == null || jc.getVehicle() == null ? null : jc.getVehicle().getRegistrationNumber(),
                a.getAssignmentType() == null ? null : a.getAssignmentType().name(),
                a.getStatus() == null ? null : a.getStatus().name(),
                a.getAssignedAt(),
                a.getAcceptedAt(),
                a.getStartedAt(),
                a.getCompletedAt(),
                a.getEstimatedHours(),
                a.getActualHours(),
                ActualDuration.hours(a.getStartedAt(), a.getCompletedAt()),
                finished ? null : minutes(a.getStartedAt(), now),
                minutes(a.getAssignedAt(), a.getAcceptedAt()));
    }

    public static TripWorkRowResponse toRow(TripWithGarage tg, Map<Long, String> garageNames, LocalDateTime now) {

        NavigationTrip t = tg.trip();
        boolean finished = t.getCompletedAt() != null;

        return new TripWorkRowResponse(
                t.getId(),
                tg.garageId(),
                garageNames.get(tg.garageId()),
                t.getTripType() == null ? null : t.getTripType().name(),
                t.getStatus() == null ? null : t.getStatus().name(),
                t.getCreatedAt(),
                t.getAcceptedAt(),
                t.getStartedAt(),
                t.getCompletedAt(),
                ActualDuration.hours(t.getStartedAt(), t.getCompletedAt()),
                finished ? null : minutes(t.getStartedAt(), now),
                minutes(t.getCreatedAt(), t.getAcceptedAt()));
    }

    /** Whole minutes from a to b, or null when either is missing or b is before a. */
    public static Long minutes(LocalDateTime a, LocalDateTime b) {
        if (a == null || b == null || b.isBefore(a)) {
            return null;
        }
        return Duration.between(a, b).toMinutes();
    }
}
