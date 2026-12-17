package com.garageos.modules.inventory.entity;

import com.garageos.core.audit.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.FieldDefaults;

/** A processed client idempotency key for a stock write (V91); a retry with the same key replays the result. */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "inventory_idempotency_key")
@FieldDefaults(level = AccessLevel.PRIVATE)
public class InventoryIdempotencyKey extends BaseEntity {

    @Column(name = "garage_id", nullable = false)
    Long garageId;

    @Column(name = "idempotency_key", nullable = false, length = 80)
    String idempotencyKey;

    @Column(nullable = false, length = 30)
    String operation;

    @Column(name = "result_id", nullable = false)
    Long resultId;
}
