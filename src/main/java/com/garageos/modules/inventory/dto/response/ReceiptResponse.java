package com.garageos.modules.inventory.dto.response;

import lombok.Builder;
import lombok.Getter;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Getter
@Builder
public class ReceiptResponse {

    private Long id;
    private Long garageId;
    private Long supplierId;
    private String supplierName;
    private String supplierInvoiceNumber;
    private LocalDateTime receivedAt;
    private String status;
    private String notes;
    private long totalCostMinor;
    private String currency;
    private LocalDateTime postedAt;
    private String postedByName;
    private String createdByName;
    private LocalDateTime createdAt;
    private List<Line> lines;

    @Getter
    @Builder
    public static class Line {
        private Long id;
        private Long itemId;
        private String itemName;
        private String partNumber;
        private String unit;
        private BigDecimal quantity;
        private long unitCostMinor;
        private long lineTotalMinor;
    }
}
