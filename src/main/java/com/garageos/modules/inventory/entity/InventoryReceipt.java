package com.garageos.modules.inventory.entity;

import com.garageos.core.audit.BaseEntity;
import com.garageos.core.enums.inventory.ReceiptStatus;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.FieldDefaults;

import java.time.LocalDateTime;

/** A stock-in receipt (V92): drafted, then posted exactly once. */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "inventory_receipt")
@FieldDefaults(level = AccessLevel.PRIVATE)
public class InventoryReceipt extends BaseEntity {

    @Column(name = "garage_id", nullable = false)
    Long garageId;

    @Column(name = "supplier_id")
    Long supplierId;

    @Column(name = "supplier_invoice_number", length = 60)
    String supplierInvoiceNumber;

    @Column(name = "received_at", nullable = false)
    LocalDateTime receivedAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    ReceiptStatus status = ReceiptStatus.DRAFT;

    @Column(length = 500)
    String notes;

    @Column(name = "total_cost_minor", nullable = false)
    long totalCostMinor;

    @Column(name = "created_by_user_id")
    Long createdByUserId;

    @Column(name = "posted_at")
    LocalDateTime postedAt;

    @Column(name = "posted_by_user_id")
    Long postedByUserId;
}
