package com.garageos.modules.inventory.repository;

import com.garageos.modules.inventory.entity.InventoryReceiptLine;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface InventoryReceiptLineRepository extends JpaRepository<InventoryReceiptLine, Long> {

    List<InventoryReceiptLine> findByReceiptIdOrderByIdAsc(Long receiptId);

    List<InventoryReceiptLine> findByReceiptIdInOrderByIdAsc(Collection<Long> receiptIds);
}
