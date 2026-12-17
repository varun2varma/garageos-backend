package com.garageos.modules.settlement.service;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SettlementFeeCalculatorTest {

    @Test
    void rupeesConvertToPaiseExactly() {
        assertThat(SettlementFeeCalculator.toMinor(new BigDecimal("10000.00"))).isEqualTo(1_000_000L);
        assertThat(SettlementFeeCalculator.toMinor(new BigDecimal("8742.5"))).isEqualTo(874_250L);
        assertThat(SettlementFeeCalculator.toMinor(BigDecimal.ZERO)).isZero();
    }

    @Test
    void negativeOrFractionalPaisaAmountsAreRejected() {
        assertThatThrownBy(() -> SettlementFeeCalculator.toMinor(new BigDecimal("-1.00")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> SettlementFeeCalculator.toMinor(new BigDecimal("1.005")))
                .isInstanceOf(ArithmeticException.class);
    }

    @Test
    void halfPercentOfTenThousandRupeesIsFiftyRupees() {
        assertThat(SettlementFeeCalculator.fee(1_000_000L, 50)).isEqualTo(5_000L);
    }

    @Test
    void feeRoundsHalfUpToWholePaisa() {
        // 0.5% of 99 paise = 0.495 -> 0; of 101 paise = 0.505 -> 1; of 8742.50 = 43.7125 -> 43.71
        assertThat(SettlementFeeCalculator.fee(99L, 50)).isZero();
        assertThat(SettlementFeeCalculator.fee(101L, 50)).isEqualTo(1L);
        assertThat(SettlementFeeCalculator.fee(874_250L, 50)).isEqualTo(4_371L);
    }

    @Test
    void invalidRatesAreRejected() {
        assertThatThrownBy(() -> SettlementFeeCalculator.fee(100L, -1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> SettlementFeeCalculator.fee(100L, 10_001)).isInstanceOf(IllegalArgumentException.class);
    }
}
