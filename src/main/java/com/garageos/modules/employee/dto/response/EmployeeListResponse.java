package com.garageos.modules.employee.dto.response;

import java.time.LocalDate;
import java.util.List;

public record EmployeeListResponse(
        List<Long> garageIds,
        LocalDate from,
        LocalDate to,
        List<EmployeeListItemResponse> employees) {
}
