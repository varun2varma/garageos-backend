package com.garageos.modules.customer.dto.response.portal;

import com.garageos.core.enums.InvoiceStatus;
import com.garageos.core.enums.PaymentStatus;
import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Builder
public class CustomerInvoiceResponse {

    private Long id;

    private String invoiceNumber;

    private String estimateNumber;

    private String jobCardNumber;

    private Long garageId;

    private InvoiceStatus invoiceStatus;

    private PaymentStatus paymentStatus;

    private BigDecimal grandTotal;

    private LocalDateTime generatedAt;

    /** 1 for the first invoice of a job; a replacement after a cancellation counts up (V99). */
    private Integer versionNumber;

    /** The cancelled invoice this one replaces (same job card), else null. */
    private Long replacesInvoiceId;

    private String replacesInvoiceNumber;

    /** When this invoice was cancelled; null while it is valid. The internal cancel reason is never exposed. */
    private LocalDateTime cancelledAt;

    /** For a cancelled invoice: the invoice that replaced it (same job card), else null. */
    private Long replacedByInvoiceId;

    private String replacedByInvoiceNumber;

    private Integer replacedByVersionNumber;

}