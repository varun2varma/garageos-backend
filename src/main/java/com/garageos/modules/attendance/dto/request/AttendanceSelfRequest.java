package com.garageos.modules.attendance.dto.request;

import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/** Optional body of a self check-in / check-out. {@code garageId} defaults to the caller's own garage. */
@Getter
@Setter
public class AttendanceSelfRequest {

    private Long garageId;

    @Size(max = 500)
    private String notes;
}
