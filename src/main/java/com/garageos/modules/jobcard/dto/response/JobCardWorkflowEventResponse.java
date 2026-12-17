package com.garageos.modules.jobcard.dto.response;

import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;

@Getter
@Builder
public class JobCardWorkflowEventResponse {

    private Long id;

    private Long jobCardId;

    private String action;

    private String fromStatus;

    private String toStatus;

    private String reason;

    private Long actorUserId;

    private String actorRole;

    /**
     * The actor's full name, resolved server-side from actorUserId when the history is read; null when the user is
     * unknown (or the event has no actor).
     */
    @lombok.Setter
    private String actorName;

    private String referenceType;

    private Long referenceId;

    private LocalDateTime createdAt;
}
