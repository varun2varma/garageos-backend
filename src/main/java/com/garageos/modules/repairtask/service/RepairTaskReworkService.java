package com.garageos.modules.repairtask.service;

import com.garageos.modules.jobcard.entity.JobCard;

import java.util.Collection;
import java.util.List;

/**
 * Reopens repair tasks for rework (after a failed quality check or a manager's return-to-repair), keeping history.
 */
public interface RepairTaskReworkService {

    /**
     * Reopens the job's repair tasks for rework.
     *
     * <ul>
     *   <li>CANCELLED tasks are never revived.</li>
     *   <li>A task whose technician is still assigned keeps that technician by default: the finished assignment stays
     *       COMPLETED (its timestamps are the first attempt's history) and the same technician gets a fresh ASSIGNED
     *       assignment for the rework, which they can accept and start like any other. Explicit reassignment
     *       (PUT /job-assignments/{id}/reassign) stays available.</li>
     *   <li>A task without a usable assignment goes back to PENDING for the manager to assign.</li>
     * </ul>
     *
     * @param taskIds only these tasks (null or empty: every task that is not CANCELLED)
     * @param remarks why (stored on the new assignments)
     * @return the user ids of the technicians who were given rework (for notifications)
     */
    ReworkResult reopenForRework(JobCard jobCard, Collection<Long> taskIds, String remarks);

    record ReworkResult(List<Long> reopenedTaskIds, List<Long> technicianUserIds, List<ReworkAssignment> assignments) {
    }

    /** A fresh rework assignment given to the task's previous technician. */
    record ReworkAssignment(Long repairTaskId, Long assignmentId, Long technicianUserId) {
    }
}
