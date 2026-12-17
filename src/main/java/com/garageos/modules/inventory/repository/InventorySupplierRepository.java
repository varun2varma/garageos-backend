package com.garageos.modules.inventory.repository;

import com.garageos.modules.inventory.entity.InventorySupplier;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface InventorySupplierRepository extends JpaRepository<InventorySupplier, Long> {

    Optional<InventorySupplier> findByIdAndGarageId(Long id, Long garageId);

    List<InventorySupplier> findByGarageIdOrderByNameAscIdAsc(Long garageId);

    List<InventorySupplier> findByGarageIdAndIdIn(Long garageId, Collection<Long> ids);

    List<InventorySupplier> findByIdIn(Collection<Long> ids);
}
