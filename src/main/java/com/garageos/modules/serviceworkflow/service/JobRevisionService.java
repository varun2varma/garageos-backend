package com.garageos.modules.serviceworkflow.service;

import com.garageos.modules.jobcard.dto.response.JobCardWorkflowEventResponse;
import com.garageos.modules.serviceworkflow.dto.request.RecordFindingRequest;
import com.garageos.modules.serviceworkflow.dto.request.RevisionActionRequest;
import com.garageos.modules.serviceworkflow.dto.response.RecordFindingResponse;
import com.garageos.modules.serviceworkflow.dto.response.RevisionActionResponse;

import java.util.List;

/**
 * Named, reasoned and audited "go back" actions on a job card (V97). There is deliberately no generic status edit:
 * each action validates the current stage, records an immutable event and never erases downstream history.
 */
public interface JobRevisionService {

    RecordFindingResponse recordFinding(Long jobCardId, RecordFindingRequest request);

    RevisionActionResponse requestReinspection(String jobCardNumber, RevisionActionRequest request);

    RevisionActionResponse returnToRepair(String jobCardNumber, RevisionActionRequest request);

    RevisionActionResponse requestEstimateRevision(String jobCardNumber, RevisionActionRequest request);

    List<JobCardWorkflowEventResponse> getEvents(String jobCardNumber);
}
