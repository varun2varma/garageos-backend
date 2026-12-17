package com.garageos.modules.employee.dto.response;

/** A garage an employee holds an ACTIVE membership in, with their employee code there. */
public record GarageRefResponse(Long garageId, String garageName, String garageCode, String employeeCode) {
}
