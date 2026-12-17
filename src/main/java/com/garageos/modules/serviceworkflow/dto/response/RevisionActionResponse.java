package com.garageos.modules.serviceworkflow.dto.response;

import com.garageos.modules.estimate.dto.response.EstimateResponse;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;
import java.util.List;

/** Result of a named revision action: the recorded event and the job card's new stage. */
@Getter
@Builder
public class RevisionActionResponse {

    private String jobCardNumber;

    private String action;

    private String fromStatus;

    /** The job card's status after the action (equal to fromStatus when the stage did not change). */
    private String toStatus;

    private String reason;

    private Long eventId;

    private LocalDateTime occurredAt;

    /** request-estimate-revision: the new revision to edit and send. */
    private EstimateResponse estimate;

    /** return-to-repair: the repair tasks reopened for rework. */
    private List<Long> reopenedRepairTaskIds;
}
