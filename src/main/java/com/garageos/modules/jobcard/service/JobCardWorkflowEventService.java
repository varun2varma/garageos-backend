package com.garageos.modules.jobcard.service;

import com.garageos.core.enums.JobCardStatus;
import com.garageos.core.enums.WorkflowEventAction;
import com.garageos.modules.jobcard.entity.JobCard;
import com.garageos.modules.jobcard.entity.JobCardWorkflowEvent;

import java.util.List;

/** Append-only history of named job-card revision actions (job_card_workflow_event). */
public interface JobCardWorkflowEventService {

    /**
     * Records one immutable event. The actor (id and roles) is always taken from the authenticated principal, never
     * from a request.
     */
    JobCardWorkflowEvent record(
            JobCard jobCard,
            WorkflowEventAction action,
            JobCardStatus fromStatus,
            JobCardStatus toStatus,
            String reason,
            String referenceType,
            Long referenceId);

    List<JobCardWorkflowEvent> history(Long jobCardId);
}
