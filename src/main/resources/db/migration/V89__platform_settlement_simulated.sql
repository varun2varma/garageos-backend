-- Test-mode platform settlement (no real money movement).
--
-- One platform_settlement row per completed payment ledger row: gross amount, the platform fee (basis points) and
-- the garage's net payable, all in paise. A platform_payout row records a SIMULATED transfer of the net amount to the
-- garage's registered bank account (a masked snapshot only, never the full account number).
--
-- The module is off unless the server sets GARAGEST_SETTLEMENT_MODE=SIMULATED; these tables are inert otherwise.

CREATE TABLE platform_settlement (
    id                  BIGSERIAL PRIMARY KEY,
    payment_id          BIGINT       NOT NULL,
    invoice_id          BIGINT       NOT NULL,
    garage_id           BIGINT       NOT NULL,
    currency            VARCHAR(3)   NOT NULL DEFAULT 'INR',
    gross_amount_minor  BIGINT       NOT NULL,
    fee_rate_bps        INTEGER      NOT NULL,
    fee_base_minor      BIGINT       NOT NULL,
    platform_fee_minor  BIGINT       NOT NULL,
    net_payable_minor   BIGINT       NOT NULL,
    status              VARCHAR(30)  NOT NULL,
    execution_mode      VARCHAR(20)  NOT NULL,
    paid_at             TIMESTAMP    NOT NULL,
    created_at          TIMESTAMP    NOT NULL,
    updated_at          TIMESTAMP,
    CONSTRAINT uq_platform_settlement_payment UNIQUE (payment_id),
    CONSTRAINT fk_platform_settlement_payment FOREIGN KEY (payment_id) REFERENCES payment (id),
    CONSTRAINT ck_platform_settlement_amounts CHECK (
        gross_amount_minor >= 0 AND platform_fee_minor >= 0 AND net_payable_minor >= 0
        AND platform_fee_minor + net_payable_minor = gross_amount_minor)
);

CREATE INDEX idx_platform_settlement_garage ON platform_settlement (garage_id);
CREATE INDEX idx_platform_settlement_status ON platform_settlement (status);

CREATE TABLE platform_payout (
    id                     BIGSERIAL PRIMARY KEY,
    settlement_id          BIGINT       NOT NULL,
    garage_id              BIGINT       NOT NULL,
    amount_minor           BIGINT       NOT NULL,
    currency               VARCHAR(3)   NOT NULL DEFAULT 'INR',
    execution_mode         VARCHAR(20)  NOT NULL,
    status                 VARCHAR(30)  NOT NULL,
    bank_account_id        BIGINT       NOT NULL,
    bank_holder_name       VARCHAR(100) NOT NULL,
    bank_name              VARCHAR(100),
    bank_ifsc              VARCHAR(11)  NOT NULL,
    bank_account_last4     VARCHAR(4)   NOT NULL,
    bank_verification      VARCHAR(30)  NOT NULL,
    initiated_by_user_id   BIGINT       NOT NULL,
    transferred_at         TIMESTAMP    NOT NULL,
    created_at             TIMESTAMP    NOT NULL,
    updated_at             TIMESTAMP,
    CONSTRAINT uq_platform_payout_settlement UNIQUE (settlement_id),
    CONSTRAINT fk_platform_payout_settlement FOREIGN KEY (settlement_id) REFERENCES platform_settlement (id),
    CONSTRAINT ck_platform_payout_amount CHECK (amount_minor >= 0)
);

CREATE INDEX idx_platform_payout_garage ON platform_payout (garage_id);
