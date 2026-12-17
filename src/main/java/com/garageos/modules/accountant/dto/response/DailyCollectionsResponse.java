package com.garageos.modules.accountant.dto.response;

import lombok.Builder;
import lombok.Getter;

import java.time.LocalDate;
import java.util.List;

/**
 * Payments recorded per day in the period (collections, not billed revenue). Only days with at least one recorded
 * payment are listed. Integer paise.
 */
@Getter
@Builder
public class DailyCollectionsResponse {

    private LocalDate from;

    private LocalDate to;

    private String currency;

    private long paymentCount;

    private long collectedMinor;

    private List<AccountantMethodTotal> byMethod;

    private List<Day> days;

    @Getter
    @Builder
    public static class Day {

        private LocalDate date;

        private long paymentCount;

        private long collectedMinor;

        private List<AccountantMethodTotal> byMethod;
    }
}
