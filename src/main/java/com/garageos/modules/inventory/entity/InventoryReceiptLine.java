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

import java.math.BigDecimal;

/** One line of a stock-in receipt (V92). */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "inventory_receipt_line")
@FieldDefaults(level = AccessLevel.PRIVATE)
public class InventoryReceiptLine extends BaseEntity {

    @Column(name = "receipt_id", nullable = false)
    Long receiptId;

    @Column(name = "item_id", nullable = false)
    Long itemId;

    @Column(nullable = false, precision = 12, scale = 3)
    BigDecimal quantity;

    @Column(name = "unit_cost_minor", nullable = false)
    long unitCostMinor;

    @Column(name = "line_total_minor", nullable = false)
    long lineTotalMinor;
}
