package com.garageos.modules.settlement.entity;

import com.garageos.core.audit.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * A SIMULATED payout of a settlement's net amount to the garage (test mode: no real money moved). Keeps a masked
 * snapshot of the bank account it was recorded against; the full account number is never stored here.
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "platform_payout")
public class PlatformPayout extends BaseEntity {

    @Column(name = "settlement_id", nullable = false, updatable = false, unique = true)
    private Long settlementId;

    @Column(name = "garage_id", nullable = false, updatable = false)
    private Long garageId;

    @Column(name = "amount_minor", nullable = false, updatable = false)
    private long amountMinor;

    @Column(nullable = false, length = 3, updatable = false)
    private String currency = "INR";

    @Column(name = "execution_mode", nullable = false, length = 20, updatable = false)
    private String executionMode;

    @Column(nullable = false, length = 30)
    private String status;

    @Column(name = "bank_account_id", nullable = false, updatable = false)
    private Long bankAccountId;

    @Column(name = "bank_holder_name", nullable = false, length = 100, updatable = false)
    private String bankHolderName;

    @Column(name = "bank_name", length = 100, updatable = false)
    private String bankName;

    @Column(name = "bank_ifsc", nullable = false, length = 11, updatable = false)
    private String bankIfsc;

    @Column(name = "bank_account_last4", nullable = false, length = 4, updatable = false)
    private String bankAccountLast4;

    @Column(name = "bank_verification", nullable = false, length = 30, updatable = false)
    private String bankVerification;

    @Column(name = "initiated_by_user_id", nullable = false, updatable = false)
    private Long initiatedByUserId;

    @Column(name = "transferred_at", nullable = false, updatable = false)
    private LocalDateTime transferredAt;
}
