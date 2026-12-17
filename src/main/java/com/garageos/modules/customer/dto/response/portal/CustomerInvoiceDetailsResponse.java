package com.garageos.modules.customer.dto.response.portal;

import com.garageos.modules.estimateitem.dto.response.EstimateItemResponse;
import com.garageos.modules.invoice.dto.response.InvoiceResponse;
import lombok.Builder;
import lombok.Data;

import java.util.List;

@Data
@Builder
public class CustomerInvoiceDetailsResponse {

    private InvoiceResponse invoice;

    private String jobCardNumber;

    private Long garageId;

    private List<EstimateItemResponse> items;

    /**
     * Invoice replacement links (V99), resolved within this invoice's own job card. [invoice] already carries
     * versionNumber, replacesInvoiceId and cancelledAt; its cancelReason is deliberately left empty for customers.
     */
    private String replacesInvoiceNumber;

    private Long replacedByInvoiceId;

    private String replacedByInvoiceNumber;

    private Integer replacedByVersionNumber;

}