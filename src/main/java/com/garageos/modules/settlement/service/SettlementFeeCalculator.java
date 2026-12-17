package com.garageos.modules.settlement.service;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Pure fee arithmetic for test-mode settlements, in paise. The fee base is the gross amount the customer paid
 * (the whole payment, GST included); the fee is {@code base * bps / 10000}, rounded half-up to a whole paisa; the
 * garage's net payable is gross minus fee, so fee + net always equals gross exactly.
 */
public final class SettlementFeeCalculator {

    private SettlementFeeCalculator() {
    }

    /** Rupees (scale 2) to paise; rejects negative or fractional-paisa amounts. */
    public static long toMinor(BigDecimal rupees) {
        if (rupees == null || rupees.signum() < 0) {
            throw new IllegalArgumentException("Amount must be zero or positive.");
        }
        return rupees.setScale(2, RoundingMode.UNNECESSARY).movePointRight(2).longValueExact();
    }

    public static long fee(long baseMinor, int feeRateBps) {
        if (baseMinor < 0 || feeRateBps < 0 || feeRateBps > 10_000) {
            throw new IllegalArgumentException("Invalid fee inputs.");
        }
        return BigDecimal.valueOf(baseMinor)
                .multiply(BigDecimal.valueOf(feeRateBps))
                .divide(BigDecimal.valueOf(10_000), 0, RoundingMode.HALF_UP)
                .longValueExact();
    }
}
