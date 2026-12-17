package com.garageos.modules.employee.repository;

import com.garageos.core.enums.garagemembership.GarageMembershipStatus;
import com.garageos.modules.employee.service.WorkStatuses;
import com.garageos.modules.garagemembership.entity.GarageMembership;
import com.garageos.modules.jobassignment.entity.JobAssignment;
import com.garageos.modules.navigation.entity.NavigationTrip;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.TypedQuery;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

@Repository
public class EmployeeWorkReadRepositoryImpl implements EmployeeWorkReadRepository {

    @PersistenceContext
    private EntityManager entityManager;

    @Override
    public List<GarageMembership> findActiveMemberships(Collection<Long> garageIds) {

        if (garageIds.isEmpty()) {
            return List.of();
        }

        return entityManager.createQuery("""
                        SELECT m FROM GarageMembership m
                        JOIN FETCH m.user
                        JOIN FETCH m.garage g
                        WHERE g.id IN :garageIds
                        AND m.status = :active
                        ORDER BY m.id
                        """, GarageMembership.class)
                .setParameter("garageIds", garageIds)
                .setParameter("active", GarageMembershipStatus.ACTIVE)
                .getResultList();
    }

    @Override
    public Map<Long, Set<String>> findRoleCodes(Collection<Long> userIds) {

        Map<Long, Set<String>> roles = new HashMap<>();

        if (userIds.isEmpty()) {
            return roles;
        }

        List<Object[]> rows = entityManager.createQuery("""
                        SELECT ur.user.id, ur.role.code FROM UserRole ur
                        WHERE ur.user.id IN :userIds
                        """, Object[].class)
                .setParameter("userIds", userIds)
                .getResultList();

        for (Object[] row : rows) {
            roles.computeIfAbsent((Long) row[0], k -> new TreeSet<>()).add(String.valueOf(row[1]));
        }

        return roles;
    }

    @Override
    public List<JobAssignment> findOpenAssignments(Collection<Long> garageIds, Long userId) {

        if (garageIds.isEmpty()) {
            return List.of();
        }

        TypedQuery<JobAssignment> query = entityManager.createQuery("""
                        SELECT a FROM JobAssignment a
                        JOIN FETCH a.jobCard jc
                        LEFT JOIN FETCH jc.vehicle
                        WHERE a.garage.id IN :garageIds
                        AND a.status IN :statuses
                        """ + (userId == null ? "" : " AND a.user.id = :userId ") + """
                        ORDER BY a.assignedAt DESC
                        """, JobAssignment.class)
                .setParameter("garageIds", garageIds)
                .setParameter("statuses", List.copyOf(WorkStatuses.OPEN_ASSIGNMENT));

        if (userId != null) {
            query.setParameter("userId", userId);
        }

        return query.getResultList();
    }

    @Override
    public List<JobAssignment> findAssignmentsTouching(Collection<Long> garageIds, Long userId,
                                                       LocalDateTime start, LocalDateTime end) {

        if (garageIds.isEmpty()) {
            return List.of();
        }

        TypedQuery<JobAssignment> query = entityManager.createQuery("""
                        SELECT a FROM JobAssignment a
                        JOIN FETCH a.jobCard jc
                        LEFT JOIN FETCH jc.vehicle
                        WHERE a.garage.id IN :garageIds
                        """ + (userId == null ? "" : " AND a.user.id = :userId ") + """
                        AND ((a.assignedAt >= :start AND a.assignedAt < :end)
                          OR (a.acceptedAt >= :start AND a.acceptedAt < :end)
                          OR (a.completedAt >= :start AND a.completedAt < :end))
                        ORDER BY a.assignedAt DESC
                        """, JobAssignment.class)
                .setParameter("garageIds", garageIds)
                .setParameter("start", start)
                .setParameter("end", end);

        if (userId != null) {
            query.setParameter("userId", userId);
        }

        return query.getResultList();
    }

    @Override
    public List<TripWithGarage> findActiveTrips(Collection<Long> garageIds, Long driverId) {

        if (garageIds.isEmpty()) {
            return List.of();
        }

        TypedQuery<Object[]> query = entityManager.createQuery("""
                        SELECT t, r.garageId FROM NavigationTrip t, NavigationRequest r
                        WHERE t.navigationRequestId = r.id
                        AND r.garageId IN :garageIds
                        AND t.status IN :statuses
                        AND t.driverId IS NOT NULL
                        """ + (driverId == null ? "" : " AND t.driverId = :driverId ") + """
                        ORDER BY t.id DESC
                        """, Object[].class)
                .setParameter("garageIds", garageIds)
                .setParameter("statuses", List.copyOf(WorkStatuses.ACTIVE_TRIP));

        if (driverId != null) {
            query.setParameter("driverId", driverId);
        }

        List<Object[]> rows = query.getResultList();

        return rows.stream().map(r -> new TripWithGarage((NavigationTrip) r[0], (Long) r[1])).toList();
    }

    @Override
    public List<TripWithGarage> findTripsTouching(Collection<Long> garageIds, Long driverId,
                                                  LocalDateTime start, LocalDateTime end) {

        if (garageIds.isEmpty()) {
            return List.of();
        }

        TypedQuery<Object[]> query = entityManager.createQuery("""
                        SELECT t, r.garageId FROM NavigationTrip t, NavigationRequest r
                        WHERE t.navigationRequestId = r.id
                        AND r.garageId IN :garageIds
                        AND t.driverId IS NOT NULL
                        """ + (driverId == null ? "" : " AND t.driverId = :driverId ") + """
                        AND ((t.createdAt >= :start AND t.createdAt < :end)
                          OR (t.completedAt >= :start AND t.completedAt < :end))
                        ORDER BY t.id DESC
                        """, Object[].class)
                .setParameter("garageIds", garageIds)
                .setParameter("start", start)
                .setParameter("end", end);

        if (driverId != null) {
            query.setParameter("driverId", driverId);
        }

        List<Object[]> rows = query.getResultList();

        return rows.stream().map(r -> new TripWithGarage((NavigationTrip) r[0], (Long) r[1])).toList();
    }
}
