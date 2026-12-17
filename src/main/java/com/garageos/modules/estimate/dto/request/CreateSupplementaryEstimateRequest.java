package com.garageos.modules.estimate.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/** Body of POST /estimates/{id}/supplementary: why additional work is needed (shown to the customer). */
@Getter
@Setter
public class CreateSupplementaryEstimateRequest {

    @NotBlank(message = "Enter the reason for the additional work.")
    @Size(max = 2000, message = "Reason must be at most 2000 characters.")
    private String reason;

    private String remarks;
}
