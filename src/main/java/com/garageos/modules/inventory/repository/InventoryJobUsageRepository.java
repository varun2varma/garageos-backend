package com.garageos.modules.inventory.repository;

import com.garageos.core.enums.inventory.JobUsageStatus;
import com.garageos.modules.inventory.entity.InventoryJobUsage;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface InventoryJobUsageRepository extends JpaRepository<InventoryJobUsage, Long> {

    Optional<InventoryJobUsage> findByIdAndGarageId(Long id, Long garageId);

    /** Row-locks one usage row (returns serialise with each other and with invoice consumption). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT u FROM InventoryJobUsage u WHERE u.id = :id")
    Optional<InventoryJobUsage> findByIdForUpdate(@Param("id") Long id);

    Optional<InventoryJobUsage> findByGarageIdAndIdempotencyKey(Long garageId, String idempotencyKey);

    List<InventoryJobUsage> findByJobCardIdOrderByUsedAtDescIdDesc(Long jobCardId);

    List<InventoryJobUsage> findByJobCardIdAndStatusOrderByUsedAtAscIdAsc(Long jobCardId, JobUsageStatus status);

    List<InventoryJobUsage> findTop200ByGarageIdAndItemIdOrderByUsedAtDescIdDesc(Long garageId, Long itemId);

    /** Locks the job's usage rows in one status (invoice consumption / cancellation). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT u FROM InventoryJobUsage u
            WHERE u.jobCardId = :jobCardId AND u.status = :status
            ORDER BY u.id
            """)
    List<InventoryJobUsage> lockByJobCardAndStatus(
            @Param("jobCardId") Long jobCardId, @Param("status") JobUsageStatus status);

    /** Locks the rows one invoice consumed (exactly the ones to revert when that invoice is cancelled). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT u FROM InventoryJobUsage u
            WHERE u.invoiceId = :invoiceId AND u.status = :status
            ORDER BY u.id
            """)
    List<InventoryJobUsage> lockByInvoiceAndStatus(
            @Param("invoiceId") Long invoiceId, @Param("status") JobUsageStatus status);

    List<InventoryJobUsage> findByGarageIdInAndStatus(Collection<Long> garageIds, JobUsageStatus status);

    List<InventoryJobUsage> findByGarageIdInAndStatusAndConsumedAtBetween(
            Collection<Long> garageIds, JobUsageStatus status, LocalDateTime from, LocalDateTime to);

    List<InventoryJobUsage> findByGarageIdInAndWastedAtBetween(
            Collection<Long> garageIds, LocalDateTime from, LocalDateTime to);

    /** Net consumed quantity of one item (detail screen "Consumed"). */
    @Query("""
            SELECT COALESCE(SUM(u.quantity - u.returnedQty - u.wastedQty), 0) FROM InventoryJobUsage u
            WHERE u.garageId = :garageId AND u.itemId = :itemId AND u.status = :status
            """)
    BigDecimal sumRemainingByItemAndStatus(
            @Param("garageId") Long garageId, @Param("itemId") Long itemId, @Param("status") JobUsageStatus status);
}
