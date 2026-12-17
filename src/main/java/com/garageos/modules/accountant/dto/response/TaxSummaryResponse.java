package com.garageos.modules.accountant.dto.response;

import lombok.Builder;
import lombok.Getter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * GST on invoices issued in the period, read from the tax snapshot persisted when each invoice was issued (V69).
 * Nothing is recalculated. Invoices issued before snapshots existed are reported separately (their CGST / SGST /
 * IGST split was never recorded). Cess is not recorded by GarageST, so {@code cessRecorded} is false and no cess
 * figure is given. Cancelled and draft invoices are excluded. Integer paise.
 */
@Getter
@Builder
public class TaxSummaryResponse {

    private LocalDate from;

    private LocalDate to;

    private String currency;

    /** Always INVOICE_SNAPSHOT. */
    private String source;

    private long snapshotInvoiceCount;

    private long taxableValueMinor;

    private long cgstMinor;

    private long sgstMinor;

    private long igstMinor;

    private long taxTotalMinor;

    private long roundOffMinor;

    private long grandTotalMinor;

    private long intraStateCount;

    private long interStateCount;

    private boolean cessRecorded;

    private List<RateRow> byRate;

    private long legacyInvoiceCount;

    private long legacySubtotalMinor;

    private long legacyDiscountMinor;

    private long legacyGstMinor;

    private long legacyGrandTotalMinor;

    private long cancelledInvoiceCount;

    @Getter
    @Builder
    public static class RateRow {

        /** GST rate in percent; null when a line has no rate recorded. */
        private BigDecimal ratePercent;

        private long lineCount;

        private long taxableValueMinor;

        private long cgstMinor;

        private long sgstMinor;

        private long igstMinor;

        private long taxMinor;
    }
}
