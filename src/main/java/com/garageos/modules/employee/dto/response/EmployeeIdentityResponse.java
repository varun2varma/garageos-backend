package com.garageos.modules.employee.dto.response;

import java.util.List;

/** Who an employee is, within the garages the caller is looking at. Roles exclude USER / CUSTOMER / SUPER_ADMIN. */
public record EmployeeIdentityResponse(
        Long userId,
        String name,
        String mobile,
        List<String> roles,
        List<GarageRefResponse> garages) {
}
