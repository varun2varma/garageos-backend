package com.garageos.modules.serviceworkflow.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/** Body of POST /jobcards/{jobCardId}/findings: a new complaint / finding raised after the inspection. */
@Getter
@Setter
public class RecordFindingRequest {

    @NotBlank(message = "Describe the finding.")
    @Size(max = 2000, message = "Finding must be at most 2000 characters.")
    private String complaint;

    private String inspectionNotes;

    private String recommendedWork;
}
