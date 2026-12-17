package com.garageos.modules.repairtask.service.impl;

import com.garageos.core.enums.JobAssignmentStatus;
import com.garageos.core.enums.RepairStatus;
import com.garageos.core.exception.BusinessException;
import com.garageos.core.security.CurrentActor;
import com.garageos.modules.identity.repository.UserRepository;
import com.garageos.modules.jobassignment.entity.JobAssignment;
import com.garageos.modules.jobassignment.repository.JobAssignmentRepository;
import com.garageos.modules.jobcard.entity.JobCard;
import com.garageos.modules.repairtask.entity.RepairTask;
import com.garageos.modules.repairtask.repository.RepairTaskRepository;
import com.garageos.modules.repairtask.service.RepairTaskReworkService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class RepairTaskReworkServiceImpl implements RepairTaskReworkService {

    private final RepairTaskRepository repairTaskRepository;
    private final JobAssignmentRepository jobAssignmentRepository;
    private final UserRepository userRepository;

    @Override
    @Transactional
    public ReworkResult reopenForRework(JobCard jobCard, Collection<Long> taskIds, String remarks) {

        List<RepairTask> tasks = repairTaskRepository.findByJobCardIdOrderById(jobCard.getId());

        Set<Long> wanted = taskIds == null ? Set.of() : new HashSet<>(taskIds);

        if (!wanted.isEmpty()) {
            Set<Long> known = new HashSet<>();
            tasks.forEach(t -> known.add(t.getId()));
            for (Long id : wanted) {
                if (!known.contains(id)) {
                    throw new BusinessException("Repair Task " + id + " does not belong to this Job Card.");
                }
            }
        }

        LocalDateTime now = LocalDateTime.now();
        Long actorId = CurrentActor.userIdOrNull();
        String note = remarks == null || remarks.isBlank() ? "Rework" : "Rework: " + remarks.trim();
        if (note.length() > 1000) {
            note = note.substring(0, 1000);
        }

        List<Long> reopened = new ArrayList<>();
        Set<Long> technicians = new LinkedHashSet<>();
        List<ReworkAssignment> newAssignments = new ArrayList<>();

        for (RepairTask task : tasks) {

            // Declined / cancelled work is never revived.
            if (task.getStatus() == RepairStatus.CANCELLED) {
                if (wanted.contains(task.getId())) {
                    throw new BusinessException("A cancelled Repair Task cannot be reopened for rework.");
                }
                continue;
            }

            if (!wanted.isEmpty() && !wanted.contains(task.getId())) {
                continue;
            }

            JobAssignment previous = task.getJobAssignment();

            if (previous != null
                    && previous.getStatus() != JobAssignmentStatus.CANCELLED
                    && previous.getUser() != null) {

                // The first attempt's assignment keeps its own timestamps as history; the same technician gets a
                // fresh assignment for the rework (accept -> start -> complete again, its own timestamps).
                JobAssignment rework = new JobAssignment();
                rework.setGarage(previous.getGarage());
                rework.setJobCard(previous.getJobCard() != null ? previous.getJobCard() : jobCard);
                rework.setEstimateItem(previous.getEstimateItem());
                rework.setRepairTask(task);
                rework.setUser(previous.getUser());
                rework.setAssignmentType(previous.getAssignmentType());
                rework.setAssignedAt(now);
                rework.setEstimatedHours(previous.getEstimatedHours());
                rework.setRemarks(note);
                rework.setStatus(JobAssignmentStatus.ASSIGNED);
                if (actorId != null) {
                    userRepository.findById(actorId).ifPresent(rework::setAssignedBy);
                }

                JobAssignment saved = jobAssignmentRepository.save(rework);
                if (saved != null) {
                    rework = saved;
                }

                task.setJobAssignment(rework);
                task.setStatus(RepairStatus.ASSIGNED);
                task.setAssignedAt(now);

                technicians.add(previous.getUser().getId());
                newAssignments.add(new ReworkAssignment(task.getId(), rework.getId(), previous.getUser().getId()));
            } else {
                task.setJobAssignment(null);
                task.setStatus(RepairStatus.PENDING);
                task.setAssignedAt(null);
            }

            task.setStartedAt(null);
            task.setCompletedAt(null);
            reopened.add(task.getId());
        }

        repairTaskRepository.saveAll(tasks);

        return new ReworkResult(reopened, new ArrayList<>(technicians), newAssignments);
    }
}
