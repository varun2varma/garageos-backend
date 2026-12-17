package com.garageos.modules.employee.service;

import com.garageos.core.enums.JobAssignmentStatus;
import com.garageos.core.enums.navigation.TripStatus;

import java.util.EnumSet;
import java.util.Set;

/** How the people portal reads existing assignment / trip statuses. No new states are introduced. */
public final class WorkStatuses {

    private WorkStatuses() {
    }

    /** An assignment still on someone's plate: not COMPLETED and not CANCELLED. */
    public static final Set<JobAssignmentStatus> OPEN_ASSIGNMENT = EnumSet.of(
            JobAssignmentStatus.ASSIGNED,
            JobAssignmentStatus.ACCEPTED,
            JobAssignmentStatus.IN_PROGRESS,
            JobAssignmentStatus.ON_HOLD,
            JobAssignmentStatus.QC_PENDING,
            JobAssignmentStatus.QC_FAILED,
            JobAssignmentStatus.REWORK);

    /** An assignment being worked on right now (started and not finished). */
    public static final Set<JobAssignmentStatus> WORKING_ASSIGNMENT = EnumSet.of(
            JobAssignmentStatus.IN_PROGRESS,
            JobAssignmentStatus.REWORK);

    /** A driver trip not yet finished or cancelled. */
    public static final Set<TripStatus> ACTIVE_TRIP = EnumSet.of(
            TripStatus.ASSIGNED,
            TripStatus.ACCEPTED,
            TripStatus.IN_PROGRESS);

    /** A trip being driven right now. */
    public static final Set<TripStatus> WORKING_TRIP = EnumSet.of(TripStatus.IN_PROGRESS);
}
