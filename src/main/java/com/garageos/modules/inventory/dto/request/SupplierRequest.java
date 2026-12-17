package com.garageos.modules.inventory.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** Create / update a supplier. {@code active} is honoured on update only (null = unchanged). */
@Data
public class SupplierRequest {

    @NotBlank
    @Size(max = 150)
    private String name;

    @Size(max = 120)
    private String contactPerson;

    @Size(max = 20)
    private String mobile;

    @Email
    @Size(max = 150)
    private String email;

    @Size(max = 15)
    private String gstin;

    @Size(max = 500)
    private String address;

    private Boolean active;
}
