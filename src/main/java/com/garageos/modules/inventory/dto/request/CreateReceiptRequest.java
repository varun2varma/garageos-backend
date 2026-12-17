package com.garageos.modules.inventory.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Data
public class CreateReceiptRequest {

    private Long supplierId;

    @Size(max = 60)
    private String supplierInvoiceNumber;

    /** Defaults to now. */
    private LocalDateTime receivedAt;

    @Size(max = 500)
    private String notes;

    @NotEmpty
    @Size(max = 100)
    @Valid
    private List<Line> lines;

    /** true = create and post in one step. */
    private Boolean post;

    @Size(max = 80)
    private String idempotencyKey;

    @Data
    public static class Line {

        @NotNull
        private Long itemId;

        @NotNull
        @DecimalMin(value = "0", inclusive = false)
        @Digits(integer = 9, fraction = 3)
        private BigDecimal quantity;

        /** Unit cost in paise. */
        @NotNull
        @Min(0)
        private Long unitCostMinor;
    }
}
