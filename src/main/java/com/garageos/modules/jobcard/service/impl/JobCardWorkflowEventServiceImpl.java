package com.garageos.modules.jobcard.service.impl;

import com.garageos.core.enums.JobCardStatus;
import com.garageos.core.enums.WorkflowEventAction;
import com.garageos.core.security.GarageScope;
import com.garageos.modules.identity.security.principal.GarageUserPrincipal;
import com.garageos.modules.jobcard.entity.JobCard;
import com.garageos.modules.jobcard.entity.JobCardWorkflowEvent;
import com.garageos.modules.jobcard.repository.JobCardWorkflowEventRepository;
import com.garageos.modules.jobcard.service.JobCardWorkflowEventService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.TreeSet;

@Service
@RequiredArgsConstructor
public class JobCardWorkflowEventServiceImpl implements JobCardWorkflowEventService {

    private final JobCardWorkflowEventRepository repository;

    @Override
    public JobCardWorkflowEvent record(
            JobCard jobCard,
            WorkflowEventAction action,
            JobCardStatus fromStatus,
            JobCardStatus toStatus,
            String reason,
            String referenceType,
            Long referenceId) {

        JobCardWorkflowEvent event = new JobCardWorkflowEvent();
        event.setJobCardId(jobCard.getId());
        event.setGarageId(jobCard.getGarage() == null ? null : jobCard.getGarage().getId());
        event.setAction(action);
        event.setFromStatus(fromStatus);
        event.setToStatus(toStatus);
        event.setReason(reason == null || reason.isBlank() ? null : reason.trim());
        event.setReferenceType(referenceType);
        event.setReferenceId(referenceId);

        GarageUserPrincipal principal = GarageScope.currentOrNull();
        if (principal != null) {
            event.setActorUserId(principal.getId());
            if (principal.getRoles() != null && !principal.getRoles().isEmpty()) {
                // Stable, sorted role list, e.g. "MANAGER" or "MANAGER,OWNER".
                String roles = String.join(",", new TreeSet<>(principal.getRoles()));
                event.setActorRole(roles.length() > 50 ? roles.substring(0, 50) : roles);
            }
        }

        return repository.save(event);
    }

    @Override
    public List<JobCardWorkflowEvent> history(Long jobCardId) {
        return repository.findByJobCardIdOrderByIdAsc(jobCardId);
    }
}
