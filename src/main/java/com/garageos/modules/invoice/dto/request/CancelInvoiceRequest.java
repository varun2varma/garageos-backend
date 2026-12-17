package com.garageos.modules.invoice.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/** Body of POST /invoices/{id}/cancel (V99). */
@Getter
@Setter
public class CancelInvoiceRequest {

    @NotBlank(message = "A reason is required to cancel an invoice.")
    @Size(max = 2000, message = "Reason must be at most 2000 characters.")
    private String reason;
}
