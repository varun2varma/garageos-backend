package com.garageos.modules.estimate.repository;

import com.garageos.core.enums.EstimateStatus;
import com.garageos.core.enums.EstimateType;
import com.garageos.modules.customer.entity.Customer;
import com.garageos.modules.estimate.entity.Estimate;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface EstimateRepository extends JpaRepository<Estimate, Long> {

    /**
     * Row lock (SELECT ... FOR UPDATE) used to serialise invoice issuance and approved-line classification
     * correction on the same estimate. Both paths take it before checking invoice existence.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from Estimate e where e.id = :id")
    Optional<Estimate> findByIdForUpdate(@Param("id") Long id);

    /**
     * Same row lock, addressed by job card (employee approval entry point). A job card can hold several estimates
     * since V97 (revisions, supplementary estimates), so this locks the job's PRIMARY estimate (see
     * {@link #primaryOf}) rather than running a single-result query that would fail with more than one row.
     */
    default Optional<Estimate> findByJobCardIdForUpdate(Long jobCardId) {
        return findByJobCardId(jobCardId).flatMap(primary -> findByIdForUpdate(primary.getId()));
    }

    /**
     * The status as stored right now. A scalar query, so it is never answered from an entity already cached in the
     * persistence context: used to re-validate state AFTER the row lock has been taken.
     */
    @Query("select e.status from Estimate e where e.id = :id")
    Optional<EstimateStatus> findStatusById(@Param("id") Long id);

    Optional<Estimate> findByEstimateNumber(String estimateNumber);

    Optional<Estimate> findTopByOrderByIdDesc();

    boolean existsByJobCardId(Long jobCardId);

    /** Every estimate of the job card (original, revisions, supplementary), oldest first. */
    List<Estimate> findByJobCardIdOrderByIdAsc(Long jobCardId);

    /**
     * The job card's PRIMARY estimate: the one the guided workflow, repair gate, invoice and reports treat as "the"
     * estimate. Never a supplementary estimate. Before V97 a job card had at most one estimate in practice and this
     * was a derived single-result query; with revisions / supplementary estimates that query threw (HTTP 500), so it
     * now picks the primary from the job's estimates instead.
     */
    default Optional<Estimate> findByJobCardId(Long jobCardId) {
        return primaryOf(findByJobCardIdOrderByIdAsc(jobCardId));
    }

    /**
     * Primary estimate of a job card's estimates (given oldest first): the latest APPROVED original / revision;
     * otherwise the latest original / revision that has not been superseded; otherwise the latest original /
     * revision; otherwise (only supplementary rows, which should not happen) the oldest row.
     */
    static Optional<Estimate> primaryOf(List<Estimate> estimates) {

        if (estimates == null || estimates.isEmpty()) {
            return Optional.empty();
        }

        Estimate approved = null;
        Estimate active = null;
        Estimate anyBase = null;

        for (Estimate e : estimates) {
            if (e.isSupplementary()) {
                continue;
            }
            anyBase = e;
            if (e.getStatus() == EstimateStatus.APPROVED) {
                approved = e;
            }
            if (e.getStatus() != EstimateStatus.SUPERSEDED) {
                active = e;
            }
        }

        if (approved != null) {
            return Optional.of(approved);
        }
        if (active != null) {
            return Optional.of(active);
        }
        if (anyBase != null) {
            return Optional.of(anyBase);
        }
        return Optional.of(estimates.get(0));
    }

    boolean existsByJobCardIdAndEstimateTypeAndStatusIn(
            Long jobCardId, EstimateType estimateType, java.util.Collection<EstimateStatus> statuses);

    List<Estimate> findByJobCardIdAndEstimateTypeAndStatusInOrderByIdAsc(
            Long jobCardId, EstimateType estimateType, java.util.Collection<EstimateStatus> statuses);

    long countByJobCardIdAndEstimateType(Long jobCardId, EstimateType estimateType);

    long countByStatus(EstimateStatus status);

    List<Estimate> findByJobCardCustomer(Customer customer);

    long countByJobCardCustomer(Customer customer);

    Optional<Estimate> findTopByJobCardGarageIdOrderByIdDesc(
            Long garageId);


    List<Estimate> findByJobCardGarageIdIn(java.util.Collection<Long> garageIds);

    List<Estimate> findByJobCardCustomerMobileNumber(String mobileNumber);
}
