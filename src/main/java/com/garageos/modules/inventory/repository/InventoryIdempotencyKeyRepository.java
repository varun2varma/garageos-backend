package com.garageos.modules.inventory.repository;

import com.garageos.modules.inventory.entity.InventoryIdempotencyKey;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface InventoryIdempotencyKeyRepository extends JpaRepository<InventoryIdempotencyKey, Long> {

    Optional<InventoryIdempotencyKey> findByGarageIdAndIdempotencyKey(Long garageId, String idempotencyKey);
}
