package com.garageos.modules.serviceworkflow.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.util.List;

/** Body of the named "go back" actions (request-reinspection, return-to-repair, request-estimate-revision). */
@Getter
@Setter
public class RevisionActionRequest {

    @NotBlank(message = "A reason is required.")
    @Size(max = 2000, message = "Reason must be at most 2000 characters.")
    private String reason;

    /** return-to-repair only (optional): the repair tasks to rework; empty means every task that is not cancelled. */
    private List<Long> repairTaskIds;
}
