package com.garageos.modules.repairtask.repository;

import com.garageos.core.enums.RepairStatus;
import com.garageos.modules.repairtask.entity.RepairTask;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface RepairTaskRepository
        extends JpaRepository<RepairTask, Long> {

    List<RepairTask> findByJobCardIdOrderById(Long jobCardId);

    List<RepairTask> findByJobCardJobCardNumberOrderById(
            String jobCardNumber);

    List<RepairTask> findByStatus(RepairStatus status);

    long countByJobCardId(Long jobCardId);

    long countByJobCardIdAndStatus(
            Long jobCardId,
            RepairStatus status);

    boolean existsByEstimateItemId(Long estimateItemId);

    Optional<RepairTask> findByEstimateItemId(Long estimateItemId);

    Optional<RepairTask> findByJobAssignmentId(Long jobAssignmentId);

    boolean existsByJobCardIdAndComplaintId(
            Long jobCardId,
            Long complaintId
    );

    Optional<RepairTask> findByJobCardIdAndComplaintId(
            Long jobCardId,
            Long complaintId
    );

    /** Since V97 a complaint can have one task per estimate (original + supplementary), so this is a list. */
    List<RepairTask> findAllByJobCardIdAndComplaintId(
            Long jobCardId,
            Long complaintId
    );

    /** Whether this estimate already created a task for the complaint (supplementary approval idempotence). */
    boolean existsByJobCardIdAndComplaintIdAndEstimateItemEstimateId(
            Long jobCardId,
            Long complaintId,
            Long estimateId
    );

    /** Tasks that still count towards "repair complete": everything except CANCELLED. */
    long countByJobCardIdAndStatusNot(
            Long jobCardId,
            RepairStatus status);

}