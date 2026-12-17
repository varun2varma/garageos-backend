package com.garageos.modules.jobassignment.dto.request;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CompleteJobRequest {

    /**
     * Optional hours the technician spent on this completion (> 0 and <= 24). When absent the server stores the
     * elapsed time between start and completion instead.
     */
    private Double actualHours;

    private String remarks;

}