package com.garageos.modules.employee.service;

import com.garageos.core.enums.JobAssignmentStatus;
import com.garageos.modules.employee.dto.response.WorkMetricsResponse;
import com.garageos.modules.garage.entity.Garage;
import com.garageos.modules.identity.entity.User;
import org.junit.jupiter.api.Test;

import java.util.List;

import static com.garageos.modules.employee.service.EmpTestData.assignment;
import static com.garageos.modules.employee.service.EmpTestData.garage;
import static com.garageos.modules.employee.service.EmpTestData.user;
import static com.garageos.modules.employee.service.EmpTestData.utc;
import static org.assertj.core.api.Assertions.assertThat;

class WorkMetricsCalculatorTest {

    private final Garage g = garage(1, "G");
    private final User u = user(10, "Ravi", "Kumar");
    private final GarageDays.Window week =
            new GarageDays.Window(utc("2026-12-10T00:00:00"), utc("2026-12-17T00:00:00"));

    @Test
    void nothingRecordedGivesNullsNotZeros() {
        WorkMetricsResponse m = WorkMetricsCalculator.compute(List.of(), List.of(), id -> week);
        assertThat(m.assignedCount()).isZero();
        assertThat(m.estimatedHoursCompleted()).isNull();
        assertThat(m.actualHoursRecorded()).isNull();
        assertThat(m.elapsedHoursCompleted()).isNull();
        assertThat(m.averageAcceptanceDelayMinutes()).isNull();
        assertThat(m.tripElapsedHours()).isNull();
    }

    @Test
    void onlyRecordsInsideTheirGaragesWindowCountAndComparablesNeedBothFigures() {
        var a = assignment(1, g, u, JobAssignmentStatus.COMPLETED, utc("2026-12-11T09:00:00"),
                utc("2026-12-11T09:30:00"), utc("2026-12-11T10:00:00"), utc("2026-12-11T11:00:00"), 2.0, null);
        var b = assignment(2, g, u, JobAssignmentStatus.COMPLETED, utc("2026-12-12T09:00:00"),
                utc("2026-12-12T10:30:00"), utc("2026-12-12T11:00:00"), utc("2026-12-12T12:30:00"), null, null);
        var outside = assignment(3, g, u, JobAssignmentStatus.COMPLETED, utc("2026-12-01T09:00:00"),
                utc("2026-12-01T09:05:00"), utc("2026-12-01T10:00:00"), utc("2026-12-01T11:00:00"), 9.0, 9.0);

        WorkMetricsResponse m = WorkMetricsCalculator.compute(List.of(a, b, outside), List.of(), id -> week);

        assertThat(m.assignedCount()).isEqualTo(2);
        assertThat(m.completedCount()).isEqualTo(2);
        assertThat(m.estimatedHoursCompleted()).isEqualTo(2.0);
        assertThat(m.completedWithEstimate()).isEqualTo(1);
        assertThat(m.elapsedHoursCompleted()).isEqualTo(2.5);
        assertThat(m.comparableEstimatedHours()).isEqualTo(2.0);
        assertThat(m.comparableElapsedHours()).isEqualTo(1.0);
        assertThat(m.comparableCount()).isEqualTo(1);
        assertThat(m.averageAcceptanceDelayMinutes()).isEqualTo(60L);
        assertThat(m.actualHoursRecorded()).isNull();
    }
}
