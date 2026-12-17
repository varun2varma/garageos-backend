package com.garageos.modules.inventory.repository;

import com.garageos.core.enums.InvoiceStatus;
import com.garageos.modules.jobcard.entity.JobCard;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

/**
 * The few job-card reads inventory needs. Recording usage and consuming it at invoice generation both take the job
 * card row lock first, so a part can never be added to a job while its invoice is being generated (and then missed).
 */
public interface InventoryJobCardRepository extends Repository<JobCard, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT j FROM JobCard j WHERE j.id = :id")
    Optional<JobCard> lockById(@Param("id") Long id);

    @Query("SELECT j.id FROM JobCard j WHERE j.jobCardNumber = :number")
    Optional<Long> findIdByJobCardNumber(@Param("number") String jobCardNumber);

    /** Invoices of the job card that are not cancelled. */
    @Query("""
            SELECT COUNT(i) FROM Invoice i
            WHERE i.estimate.jobCard.id = :jobCardId AND i.invoiceStatus <> :cancelled
            """)
    long countInvoicesNotInStatus(@Param("jobCardId") Long jobCardId, @Param("cancelled") InvoiceStatus cancelled);
}
