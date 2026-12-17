package com.garageos.modules.inventory.repository;

import com.garageos.core.enums.inventory.ReceiptStatus;
import com.garageos.modules.inventory.entity.InventoryReceipt;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface InventoryReceiptRepository extends JpaRepository<InventoryReceipt, Long> {

    Optional<InventoryReceipt> findByIdAndGarageId(Long id, Long garageId);

    /** Row-locks the receipt so it can only be posted once. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM InventoryReceipt r WHERE r.id = :id AND r.garageId = :garageId")
    Optional<InventoryReceipt> findByIdAndGarageIdForUpdate(@Param("id") Long id, @Param("garageId") Long garageId);

    Page<InventoryReceipt> findByGarageId(Long garageId, Pageable pageable);

    Page<InventoryReceipt> findByGarageIdAndStatus(Long garageId, ReceiptStatus status, Pageable pageable);
}
