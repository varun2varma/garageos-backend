package com.garageos.modules.employee.repository;

import com.garageos.modules.garagemembership.entity.GarageMembership;
import com.garageos.modules.jobassignment.entity.JobAssignment;
import com.garageos.modules.navigation.entity.NavigationTrip;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Read-only queries behind the Employee Management Portal. Every method is scoped to the given garage ids at query
 * level (CLAUDE.md §10). Work data comes only from the existing job_assignments table and navigation trips (drivers);
 * nothing here writes.
 */
public interface EmployeeWorkReadRepository {

    /** A navigation trip with the garage it belongs to (trips carry the garage on their navigation request). */
    record TripWithGarage(NavigationTrip trip, Long garageId) {
    }

    /** ACTIVE memberships of the garages, with user and garage loaded. */
    List<GarageMembership> findActiveMemberships(Collection<Long> garageIds);

    /** Role codes held by each user (user_roles), keyed by user id. */
    Map<Long, Set<String>> findRoleCodes(Collection<Long> userIds);

    /** Assignments not finished or cancelled; {@code userId} null = everyone in the garages. */
    List<JobAssignment> findOpenAssignments(Collection<Long> garageIds, Long userId);

    /**
     * Assignments assigned, accepted or completed in [start, end); {@code userId} null = everyone. Job card and
     * vehicle are loaded.
     */
    List<JobAssignment> findAssignmentsTouching(Collection<Long> garageIds, Long userId,
                                                LocalDateTime start, LocalDateTime end);

    /** Trips ASSIGNED / ACCEPTED / IN_PROGRESS; {@code driverId} null = every driver of the garages. */
    List<TripWithGarage> findActiveTrips(Collection<Long> garageIds, Long driverId);

    /** Trips created or completed in [start, end); {@code driverId} null = every driver. */
    List<TripWithGarage> findTripsTouching(Collection<Long> garageIds, Long driverId,
                                           LocalDateTime start, LocalDateTime end);
}
