package com.garageos.modules.inventory.controller;

/** @PreAuthorize expressions shared by the inventory controllers. */
final class InventoryRoles {

    private InventoryRoles() {
    }

    /** Catalogue, stock-in, adjustments, suppliers, receipts, photos, barcodes. */
    static final String WRITE = "hasRole('INVENTORY_MANAGER')";

    static final String OVERSIGHT = "hasAnyRole('INVENTORY_MANAGER', 'OWNER', 'MANAGER')";

    static final String LOOKUP =
            "hasAnyRole('INVENTORY_MANAGER', 'OWNER', 'MANAGER', 'SERVICE_ADVISOR', 'TECHNICIAN')";

    /** Scanner / read-only item views: every staff role that scans, incl. ACCOUNTANT and CASHIER. */
    static final String SCAN =
            "hasAnyRole('INVENTORY_MANAGER', 'OWNER', 'MANAGER', 'SERVICE_ADVISOR', 'TECHNICIAN', 'ACCOUNTANT', 'CASHIER')";

    /** Anyone working a job may record / return parts used on it (product decision 2026-12-17). */
    static final String USAGE =
            "hasAnyRole('TECHNICIAN', 'MANAGER', 'SERVICE_ADVISOR', 'INVENTORY_MANAGER', 'OWNER')";

    static final String LABELS = "hasAnyRole('INVENTORY_MANAGER', 'OWNER', 'MANAGER')";
}
