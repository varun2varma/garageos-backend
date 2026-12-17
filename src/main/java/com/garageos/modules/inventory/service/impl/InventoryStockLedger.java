package com.garageos.modules.inventory.service.impl;

import com.garageos.core.enums.inventory.StockMovementType;
import com.garageos.core.enums.inventory.StockReferenceType;
import com.garageos.core.exception.BusinessException;
import com.garageos.modules.inventory.entity.InventoryIdempotencyKey;
import com.garageos.modules.inventory.entity.InventoryItem;
import com.garageos.modules.inventory.entity.StockMovement;
import com.garageos.modules.inventory.repository.InventoryIdempotencyKeyRepository;
import com.garageos.modules.inventory.repository.InventoryItemRepository;
import com.garageos.modules.inventory.repository.StockMovementRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Optional;

/**
 * The single place shelf stock (inventory_item.quantity, "Available") changes. Callers hold the item row lock
 * ({@code findByIdAndGarageIdForUpdate}) and an open transaction; this writes the append-only ledger row, enforces
 * the no-negative rule and keeps the weighted-average unit cost. It also stores / replays idempotency keys.
 */
@Component
@RequiredArgsConstructor
public class InventoryStockLedger {

    public static final int QTY_SCALE = 3;

    private final InventoryItemRepository itemRepository;
    private final StockMovementRepository movementRepository;
    private final InventoryIdempotencyKeyRepository idempotencyRepository;

    /** Applies the delta to the (already locked) item and writes the ledger row. */
    public StockMovement apply(
            InventoryItem item, StockMovementType type, BigDecimal quantity, String reason, Long jobCardId,
            Long userId, StockReferenceType referenceType, Long referenceId, Long unitCostSnapshotMinor) {

        BigDecimal delta = type == StockMovementType.STOCK_OUT ? quantity.negate() : quantity;
        BigDecimal balance = item.getQuantity().add(delta);

        if (balance.signum() < 0) {
            throw new BusinessException(
                    "Insufficient stock. Available: " + item.getQuantity().stripTrailingZeros().toPlainString()
                            + " " + item.getUnit() + ".");
        }

        item.setQuantity(scale(balance));
        itemRepository.saveAndFlush(item);

        StockMovement movement = new StockMovement();
        movement.setItem(item);
        movement.setGarageId(item.getGarageId());
        movement.setType(type);
        movement.setQuantity(delta);
        movement.setBalanceAfter(item.getQuantity());
        movement.setReason(reason);
        movement.setJobCardId(jobCardId);
        movement.setPerformedByUserId(userId);
        movement.setReferenceType(referenceType);
        movement.setReferenceId(referenceId);
        movement.setUnitCostSnapshotMinor(unitCostSnapshotMinor);

        return movementRepository.save(movement);
    }

    /**
     * Weighted-average cost update for stock about to be received (call BEFORE the quantity increases):
     * newAvg = (available x oldAvg + qty x unitCost) / (available + qty), rounded half-up to the paisa. With no
     * previous cost the received unit cost becomes the average (existing uncosted stock cannot be valued).
     */
    public void applyReceivedCost(InventoryItem item, BigDecimal receivedQty, long unitCostMinor) {
        item.setAverageUnitCostMinor(weightedAverage(
                item.getQuantity(), item.getAverageUnitCostMinor(), receivedQty, unitCostMinor));
    }

    public static long weightedAverage(BigDecimal onHand, Long oldAvg, BigDecimal receivedQty, long unitCostMinor) {

        BigDecimal available = onHand == null || onHand.signum() < 0 ? BigDecimal.ZERO : onHand;

        if (oldAvg == null || available.signum() == 0) {
            return unitCostMinor;
        }

        BigDecimal total = available.add(receivedQty);

        if (total.signum() <= 0) {
            return unitCostMinor;
        }

        BigDecimal value = available.multiply(BigDecimal.valueOf(oldAvg))
                .add(receivedQty.multiply(BigDecimal.valueOf(unitCostMinor)));

        return value.divide(total, 0, RoundingMode.HALF_UP).longValueExact();
    }

    // ------------------------------------------------------------------
    // Idempotency
    // ------------------------------------------------------------------

    /** The result id of an already-processed key for this operation; a key reused for another operation is refused. */
    public Optional<Long> replay(Long garageId, String key, String operation) {

        if (key == null) {
            return Optional.empty();
        }

        return idempotencyRepository.findByGarageIdAndIdempotencyKey(garageId, key).map(existing -> {
            if (!operation.equals(existing.getOperation())) {
                throw new BusinessException("This idempotency key was already used for a different request.");
            }
            return existing.getResultId();
        });
    }

    public void remember(Long garageId, String key, String operation, Long resultId) {

        if (key == null) {
            return;
        }

        InventoryIdempotencyKey row = new InventoryIdempotencyKey();
        row.setGarageId(garageId);
        row.setIdempotencyKey(key);
        row.setOperation(operation);
        row.setResultId(resultId);

        idempotencyRepository.save(row);
    }

    /** Header wins over body; blank = none. */
    public static String key(String header, String body) {

        String raw = header != null && !header.isBlank() ? header : body;

        if (raw == null || raw.isBlank()) {
            return null;
        }

        String trimmed = raw.trim();

        if (trimmed.length() > 80) {
            throw new BusinessException("Idempotency key is too long (max 80 characters).");
        }

        return trimmed;
    }

    public static BigDecimal scale(BigDecimal value) {
        return value.setScale(QTY_SCALE, RoundingMode.HALF_UP);
    }

    /** quantity x unit cost in paise, rounded half-up; null cost = null value. */
    public static Long value(BigDecimal quantity, Long unitCostMinor) {

        if (unitCostMinor == null || quantity == null) {
            return null;
        }

        return quantity.multiply(BigDecimal.valueOf(unitCostMinor)).setScale(0, RoundingMode.HALF_UP).longValueExact();
    }
}
