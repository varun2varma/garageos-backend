package com.garageos.modules.invoice.entity;

import com.garageos.core.audit.BaseEntity;
import com.garageos.core.enums.InvoiceStatus;
import com.garageos.core.enums.PaymentStatus;
import com.garageos.core.enums.catalog.SupplyType;
import com.garageos.modules.estimate.entity.Estimate;
import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "invoice")
@FieldDefaults(level = AccessLevel.PRIVATE)
public class Invoice extends BaseEntity {

    @Column(nullable = false, unique = true)
    String invoiceNumber;

    /**
     * The job's primary estimate. Many-to-one since V99: a cancelled invoice and its replacement reference the same
     * estimate (at most one non-cancelled invoice per estimate, enforced by a partial unique index). The invoice
     * also bills the kept lines of the job's approved supplementary estimates (V97).
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "estimate_id", nullable = false)
    Estimate estimate;

    /** 1 for the first invoice of a job; each replacement after a cancellation counts up (V99). */
    @Column(name = "version_number", nullable = false)
    Integer versionNumber = 1;

    /** The cancelled invoice this one replaces (V99). */
    @Column(name = "replaces_invoice_id")
    Long replacesInvoiceId;

    @Column(name = "cancel_reason", columnDefinition = "TEXT")
    String cancelReason;

    @Column(name = "cancelled_at")
    LocalDateTime cancelledAt;

    @Column(name = "cancelled_by_user_id")
    Long cancelledByUserId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    InvoiceStatus invoiceStatus;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    PaymentStatus paymentStatus;

    @Column(nullable = false, precision = 12, scale = 2)
    BigDecimal subtotal;

    @Column(nullable = false, precision = 12, scale = 2)
    BigDecimal discount;

    @Column(nullable = false, precision = 12, scale = 2)
    BigDecimal gst;

    @Column(nullable = false, precision = 12, scale = 2)
    BigDecimal grandTotal;

    @Column(columnDefinition = "TEXT")
    String remarks;

    /** Who generated this invoice (V82). Null for historical rows. */
    @Column(name = "generated_by_user_id")
    Long generatedByUserId;

    @Column(nullable = false)
    private LocalDateTime generatedAt;

    /**
     * Customer-payment-authorization investigation (V55): receivePayment()
     * already guards same-transaction double-payment via the PAID check,
     * but without row-level protection two concurrent requests could both
     * read PENDING before either commits. Standard JPA optimistic locking,
     * scoped to this entity only — not added to BaseEntity.
     */
    @Version
    @Column(nullable = false)
    private Long version;

    /** True when the canonical per-line tax snapshot below exists (false = legacy invoice). */
    @Column(name = "tax_snapshot", nullable = false)
    private boolean taxSnapshot = false;

    /** Total GST including the GST contained in tax-inclusive prices. [gst] keeps its legacy meaning. */
    @Column(name = "tax_total", precision = 12, scale = 2)
    private BigDecimal taxTotal;

    @Column(name = "cgst_total", precision = 12, scale = 2)
    private BigDecimal cgstTotal;

    @Column(name = "sgst_total", precision = 12, scale = 2)
    private BigDecimal sgstTotal;

    @Column(name = "igst_total", precision = 12, scale = 2)
    private BigDecimal igstTotal;

    /** Whole-rupee round-off already included in grandTotal. */
    @Column(name = "round_off", precision = 12, scale = 2)
    private BigDecimal roundOff;

    @Enumerated(EnumType.STRING)
    @Column(name = "supply_type", length = 20)
    private SupplyType supplyType;

    @Column(name = "supplier_gstin", length = 15)
    private String supplierGstin;

    @Column(name = "supplier_state", length = 100)
    private String supplierState;

    @Column(name = "place_of_supply_state", length = 100)
    private String placeOfSupplyState;
}