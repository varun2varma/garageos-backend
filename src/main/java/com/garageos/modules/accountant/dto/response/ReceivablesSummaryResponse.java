package com.garageos.modules.accountant.dto.response;

import lombok.Builder;
import lombok.Getter;

import java.time.LocalDate;
import java.util.List;

/**
 * Money still owed on issued invoices, aged by days since the invoice was issued (invoices carry no due date, so
 * age is not "overdue"). Credit overdue is reported separately from the Owner credit due dates. Integer paise.
 */
@Getter
@Builder
public class ReceivablesSummaryResponse {

    private LocalDate asOf;

    private String currency;

    /** Always DAYS_SINCE_ISSUE. */
    private String ageBasis;

    private long invoiceCount;

    private long partiallyPaidCount;

    private long totalOutstandingMinor;

    private List<Bucket> buckets;

    private long creditOverdueCount;

    private long creditOverdueMinor;

    @Getter
    @Builder
    public static class Bucket {

        /** DAYS_0_30, DAYS_31_60, DAYS_61_90, DAYS_OVER_90. */
        private String key;

        private int fromDays;

        /** Inclusive upper bound; null for the open-ended last bucket. */
        private Integer toDays;

        private long count;

        private long outstandingMinor;
    }
}
