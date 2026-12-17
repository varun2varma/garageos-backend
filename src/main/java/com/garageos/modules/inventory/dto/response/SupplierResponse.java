package com.garageos.modules.inventory.dto.response;

import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;

@Getter
@Builder
public class SupplierResponse {

    private Long id;
    private Long garageId;
    private String name;
    private String contactPerson;
    private String mobile;
    private String email;
    private String gstin;
    private String address;
    private boolean active;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
