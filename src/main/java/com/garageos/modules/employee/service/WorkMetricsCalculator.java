package com.garageos.modules.employee.service;

import com.garageos.core.util.ActualDuration;
import com.garageos.modules.employee.dto.response.WorkMetricsResponse;
import com.garageos.modules.employee.mapper.WorkRowMapper;
import com.garageos.modules.employee.repository.EmployeeWorkReadRepository.TripWithGarage;
import com.garageos.modules.jobassignment.entity.JobAssignment;
import com.garageos.modules.navigation.entity.NavigationTrip;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Collection;
import java.util.function.Function;

/**
 * Pure period metrics over assignments and trips (see {@link WorkMetricsResponse} for definitions). Each record is
 * judged against its own garage's period window. Sums are null when no record contributed (never 0 for "not
 * recorded"). No ranking or score is produced.
 */
public final class WorkMetricsCalculator {

    private WorkMetricsCalculator() {
    }

    public static WorkMetricsResponse compute(
            Collection<JobAssignment> assignments,
            Collection<TripWithGarage> trips,
            Function<Long, GarageDays.Window> windowForGarage) {

        int assigned = 0;
        int accepted = 0;
        int completed = 0;
        Sum estimated = new Sum();
        Sum actual = new Sum();
        Sum elapsed = new Sum();
        Sum comparableEst = new Sum();
        Sum comparableElapsed = new Sum();
        long delayTotal = 0;
        int delayCount = 0;

        for (JobAssignment a : assignments) {

            GarageDays.Window w = windowForGarage.apply(a.getGarage() == null ? null : a.getGarage().getId());
            if (w == null) {
                continue;
            }

            if (w.contains(a.getAssignedAt())) {
                assigned++;
            }

            if (w.contains(a.getAcceptedAt())) {
                accepted++;
                Long delay = WorkRowMapper.minutes(a.getAssignedAt(), a.getAcceptedAt());
                if (delay != null) {
                    delayTotal += delay;
                    delayCount++;
                }
            }

            if (w.contains(a.getCompletedAt())) {
                completed++;
                Double est = a.getEstimatedHours();
                Double el = ActualDuration.hours(a.getStartedAt(), a.getCompletedAt());
                estimated.add(est);
                actual.add(a.getActualHours());
                elapsed.add(el);
                if (est != null && el != null) {
                    comparableEst.add(est);
                    comparableElapsed.add(el);
                }
            }
        }

        int tripsAssigned = 0;
        int tripsCompleted = 0;
        Sum tripElapsed = new Sum();

        for (TripWithGarage tg : trips) {

            GarageDays.Window w = windowForGarage.apply(tg.garageId());
            if (w == null) {
                continue;
            }
            NavigationTrip t = tg.trip();

            if (w.contains(t.getCreatedAt())) {
                tripsAssigned++;
            }
            if (w.contains(t.getCompletedAt())) {
                tripsCompleted++;
                tripElapsed.add(ActualDuration.hours(t.getStartedAt(), t.getCompletedAt()));
            }
        }

        return new WorkMetricsResponse(
                assigned,
                accepted,
                completed,
                estimated.value(),
                estimated.count,
                actual.value(),
                actual.count,
                elapsed.value(),
                elapsed.count,
                comparableEst.value(),
                comparableElapsed.value(),
                comparableEst.count,
                delayCount == 0 ? null : Math.round((double) delayTotal / delayCount),
                delayCount,
                tripsAssigned,
                tripsCompleted,
                tripElapsed.value());
    }

    /** Sum of the non-null, finite, non-negative values; null when there were none. */
    private static final class Sum {

        private BigDecimal total = BigDecimal.ZERO;
        private int count;

        void add(Double v) {
            if (v == null || v.isNaN() || v.isInfinite() || v < 0) {
                return;
            }
            total = total.add(BigDecimal.valueOf(v));
            count++;
        }

        Double value() {
            return count == 0 ? null : total.setScale(2, RoundingMode.HALF_UP).doubleValue();
        }
    }
}
