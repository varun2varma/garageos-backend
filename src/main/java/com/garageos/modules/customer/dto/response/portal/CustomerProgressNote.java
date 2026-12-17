package com.garageos.modules.customer.dto.response.portal;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * A customer-safe "current update" for one of the customer's own job cards while it is being redone: additional
 * work waiting for approval, extra quality work after a failed check, the final re-check, a replaced invoice.
 *
 * Derived on every read from existing records (estimates, quality-check attempts, invoices); nothing is stored. The
 * wording is fixed customer copy: it never carries quality-check remarks, technician or inspector names, or the
 * internal cancellation / rework reason.
 */
@Data
@Builder
public class CustomerProgressNote {

    /** Stable machine code (see {@code CustomerProgressNotes}); the app may style by it, never parse the text. */
    private String code;

    private String title;

    private String message;

    /** Short "Next step" label, when there is a meaningful one; null otherwise. */
    private String nextStep;

    /** True when the customer has to decide something (e.g. approve additional work). */
    private boolean actionRequired;

    /** The customer's own estimate this note is about (supplementary approval), else null. */
    private Long estimateId;

    /** The customer's own current invoice this note is about (updated invoice), else null. */
    private Long invoiceId;

    /** When the underlying record last changed (server clock, same convention as the other timestamps). */
    private LocalDateTime updatedAt;
}
