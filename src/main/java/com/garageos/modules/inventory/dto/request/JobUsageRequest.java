package com.garageos.modules.inventory.dto.request;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;

/** Record a part used on a job card (Available -> In progress). One of jobCardId / jobCardNumber is required. */
@Data
public class JobUsageRequest {

    private Long jobCardId;

    @Size(max = 60)
    private String jobCardNumber;

    @NotNull
    private Long itemId;

    @NotNull
    @DecimalMin(value = "0", inclusive = false)
    @Digits(integer = 9, fraction = 3)
    private BigDecimal quantity;

    @Size(max = 255)
    private String notes;

    @Size(max = 80)
    private String idempotencyKey;
}
