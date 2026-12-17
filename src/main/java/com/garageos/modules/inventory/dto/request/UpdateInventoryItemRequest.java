package com.garageos.modules.inventory.dto.request;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;

/** Catalogue fields only - quantity changes exclusively through stock movements. */
@Data
public class UpdateInventoryItemRequest {

    @NotBlank
    @Size(max = 150)
    private String name;

    @Size(max = 60)
    private String partNumber;

    @NotBlank
    @Size(max = 20)
    private String unit;

    @NotNull
    @DecimalMin("0")
    @Digits(integer = 9, fraction = 3)
    private BigDecimal reorderLevel;

    @NotNull
    private Boolean active;

    // New optional fields (V90). null = leave unchanged, so older clients that do not send them keep working.

    /** 0 clears the supplier. */
    @Min(0)
    private Long supplierId;

    /** "" clears. */
    @Size(max = 60)
    private String rackLocation;

    /** "" clears. */
    @Size(max = 60)
    private String category;

    @Min(0)
    private Long sellingPriceMinor;

    /** Catalogue correction of the weighted-average unit cost, in paise. */
    @Min(0)
    private Long averageUnitCostMinor;
}
