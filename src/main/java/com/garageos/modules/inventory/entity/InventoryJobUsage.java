package com.garageos.modules.inventory.entity;

import com.garageos.core.audit.BaseEntity;
import com.garageos.core.enums.inventory.JobUsageStatus;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.FieldDefaults;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * A part recorded as used on a job card (V93). {@link #quantity} is what was taken from the shelf; returns and
 * wastage reduce the net {@link #remaining()}, which is what is In progress (status IN_PROGRESS) or consumed by the
 * job's invoice (status CONSUMED, tied to {@link #invoiceId}).
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "inventory_job_usage")
@FieldDefaults(level = AccessLevel.PRIVATE)
public class InventoryJobUsage extends BaseEntity {

    @Column(name = "garage_id", nullable = false)
    Long garageId;

    @Column(name = "item_id", nullable = false)
    Long itemId;

    @Column(name = "job_card_id", nullable = false)
    Long jobCardId;

    @Column(nullable = false, precision = 12, scale = 3)
    BigDecimal quantity;

    @Column(name = "returned_qty", nullable = false, precision = 12, scale = 3)
    BigDecimal returnedQty = BigDecimal.ZERO;

    @Column(name = "wasted_qty", nullable = false, precision = 12, scale = 3)
    BigDecimal wastedQty = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    JobUsageStatus status = JobUsageStatus.IN_PROGRESS;

    @Column(name = "unit_cost_snapshot_minor")
    Long unitCostSnapshotMinor;

    @Column(name = "used_by_user_id")
    Long usedByUserId;

    @Column(name = "used_at", nullable = false)
    LocalDateTime usedAt;

    @Column(name = "consumed_at")
    LocalDateTime consumedAt;

    @Column(name = "invoice_id")
    Long invoiceId;

    @Column(name = "wasted_at")
    LocalDateTime wastedAt;

    @Column(name = "idempotency_key", length = 80)
    String idempotencyKey;

    @Column(length = 255)
    String notes;

    /** Net quantity still attributed to the job: taken minus returned minus wasted. */
    public BigDecimal remaining() {
        return quantity.subtract(returnedQty).subtract(wastedQty);
    }
}
