package com.garageos.modules.settlement.entity;

import com.garageos.core.audit.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * One settlement per completed payment ledger row (test mode): the gross amount the customer paid, the platform fee
 * and the garage's net payable, all in paise. Amounts are computed by the server and never rewritten afterwards.
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "platform_settlement")
public class PlatformSettlement extends BaseEntity {

    @Column(name = "payment_id", nullable = false, updatable = false, unique = true)
    private Long paymentId;

    @Column(name = "invoice_id", nullable = false, updatable = false)
    private Long invoiceId;

    @Column(name = "garage_id", nullable = false, updatable = false)
    private Long garageId;

    @Column(nullable = false, length = 3, updatable = false)
    private String currency = "INR";

    @Column(name = "gross_amount_minor", nullable = false, updatable = false)
    private long grossAmountMinor;

    @Column(name = "fee_rate_bps", nullable = false, updatable = false)
    private int feeRateBps;

    @Column(name = "fee_base_minor", nullable = false, updatable = false)
    private long feeBaseMinor;

    @Column(name = "platform_fee_minor", nullable = false, updatable = false)
    private long platformFeeMinor;

    @Column(name = "net_payable_minor", nullable = false, updatable = false)
    private long netPayableMinor;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private SettlementStatus status;

    @Column(name = "execution_mode", nullable = false, length = 20, updatable = false)
    private String executionMode;

    @Column(name = "paid_at", nullable = false, updatable = false)
    private LocalDateTime paidAt;
}
