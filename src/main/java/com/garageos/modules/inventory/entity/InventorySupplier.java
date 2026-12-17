package com.garageos.modules.inventory.entity;

import com.garageos.core.audit.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.FieldDefaults;

/** A parts supplier of one garage (V90). */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "inventory_supplier")
@FieldDefaults(level = AccessLevel.PRIVATE)
public class InventorySupplier extends BaseEntity {

    @Column(name = "garage_id", nullable = false)
    Long garageId;

    @Column(nullable = false, length = 150)
    String name;

    @Column(name = "contact_person", length = 120)
    String contactPerson;

    @Column(length = 20)
    String mobile;

    @Column(length = 150)
    String email;

    @Column(length = 15)
    String gstin;

    @Column(length = 500)
    String address;

    @Column(nullable = false)
    boolean active = true;
}
