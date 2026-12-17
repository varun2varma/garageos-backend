package com.garageos.modules.qualitycheck.dto.response;

import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;

@Getter
@Builder
public class QualityCheckAttemptResponse {

    private Long id;

    private Long jobCardId;

    private Integer attemptNumber;

    /** PASSED or FAILED. */
    private String result;

    private String inspectedBy;

    private Long inspectedByUserId;

    private String remarks;

    private LocalDateTime inspectedAt;
}
