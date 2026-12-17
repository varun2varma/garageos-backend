package com.garageos.modules.attendance.repository;

import com.garageos.modules.attendance.entity.EmployeeAttendance;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** Every query is scoped by garage id (CLAUDE.md §10). */
public interface EmployeeAttendanceRepository extends JpaRepository<EmployeeAttendance, Long> {

    Optional<EmployeeAttendance> findByGarageIdAndUserIdAndWorkDate(Long garageId, Long userId, LocalDate workDate);

    List<EmployeeAttendance> findByGarageIdInAndWorkDateBetweenOrderByWorkDateDescIdDesc(
            Collection<Long> garageIds, LocalDate from, LocalDate to);

    List<EmployeeAttendance> findByGarageIdInAndUserIdAndWorkDateBetweenOrderByWorkDateDescIdDesc(
            Collection<Long> garageIds, Long userId, LocalDate from, LocalDate to);
}
