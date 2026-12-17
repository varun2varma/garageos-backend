package com.garageos.modules.attendance.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.time.OffsetDateTime;

/** An owner/manager recording a day that has no attendance row yet (the employee forgot to check in). */
@Getter
@Setter
public class AttendanceRecordRequest {

    private Long garageId;

    @NotNull
    private Long userId;

    @NotNull
    private LocalDate workDate;

    private OffsetDateTime checkInAt;

    private OffsetDateTime checkOutAt;

    private Boolean absent;

    @NotBlank
    @Size(max = 500)
    private String reason;

    @Size(max = 500)
    private String notes;
}
