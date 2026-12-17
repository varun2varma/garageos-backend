package com.garageos.modules.employee.service;

import com.garageos.modules.employee.dto.response.EmployeeActiveWorkResponse;
import com.garageos.modules.employee.dto.response.EmployeeListResponse;
import com.garageos.modules.employee.dto.response.EmployeeSummaryResponse;
import com.garageos.modules.employee.dto.response.EmployeeWorkSummaryResponse;
import com.garageos.modules.identity.security.principal.GarageUserPrincipal;

import java.time.LocalDate;

/** Employee Management Portal reads (OWNER, MANAGER). Read-only; no rankings or scores. */
public interface EmployeeService {

    EmployeeSummaryResponse summary(GarageUserPrincipal principal, Long garageId, boolean allGarages);

    EmployeeListResponse list(GarageUserPrincipal principal, Long garageId, boolean allGarages,
                              LocalDate from, LocalDate to, String role);

    EmployeeWorkSummaryResponse workSummary(GarageUserPrincipal principal, Long userId, Long garageId,
                                            boolean allGarages, LocalDate from, LocalDate to);

    EmployeeActiveWorkResponse activeWork(GarageUserPrincipal principal, Long userId, Long garageId,
                                          boolean allGarages);
}
