package com.garageos.modules.serviceworkflow.dto.response;

import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class RecordFindingResponse {

    private Long jobCardId;

    private String jobCardStatus;

    private Long complaintId;

    private String complaint;

    private Long inspectionId;

    private Long eventId;
}
