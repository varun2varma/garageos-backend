package com.garageos.modules.inventory.dto.request;

import com.garageos.core.enums.inventory.ReturnCondition;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class JobUsageReturnRequest {

    @NotNull
    @DecimalMin(value = "0", inclusive = false)
    @Digits(integer = 9, fraction = 3)
    private BigDecimal quantity;

    @NotNull
    private ReturnCondition condition;

    @Size(max = 255)
    private String notes;

    @Size(max = 80)
    private String idempotencyKey;
}
