package com.garageos.modules.inventory.dto.request;

import com.garageos.core.enums.inventory.StockMovementType;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class StockMovementRequest {

    @NotNull
    private StockMovementType type;

    /**
     * STOCK_IN / STOCK_OUT: a positive amount. ADJUSTMENT: a signed,
     * non-zero delta (negative reduces stock). Validated in the service.
     */
    @NotNull
    @Digits(integer = 9, fraction = 3)
    private BigDecimal quantity;

    /** Reference / reason. Mandatory for ADJUSTMENT. */
    @Size(max = 255)
    private String reason;

    /** STOCK_OUT only: issue the part against this job card (same garage). */
    @Size(max = 60)
    private String jobCardNumber;

    /** Optional: MANUAL (default), COUNT or WASTAGE. Receipt / job references are set by their own endpoints. */
    @Size(max = 20)
    private String referenceType;

    /** STOCK_IN only: unit cost in paise; updates the weighted-average cost. */
    @Min(0)
    private Long unitCostMinor;

    /** Optional (the Idempotency-Key header wins): a retry with the same key never moves stock twice. */
    @Size(max = 80)
    private String idempotencyKey;
}
