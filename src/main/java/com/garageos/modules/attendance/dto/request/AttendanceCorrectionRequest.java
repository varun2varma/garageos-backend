package com.garageos.modules.attendance.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.time.OffsetDateTime;

/**
 * An owner/manager correction. Times carry their offset (e.g. {@code 2026-12-17T09:00:00+05:30} or UTC {@code Z}).
 * {@code absent=true} marks the day absent (no times). Otherwise check-in is required and check-out is optional.
 */
@Getter
@Setter
public class AttendanceCorrectionRequest {

    private OffsetDateTime checkInAt;

    private OffsetDateTime checkOutAt;

    private Boolean absent;

    @NotBlank
    @Size(max = 500)
    private String reason;

    @Size(max = 500)
    private String notes;
}
