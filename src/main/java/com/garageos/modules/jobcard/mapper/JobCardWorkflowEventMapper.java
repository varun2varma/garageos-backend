package com.garageos.modules.jobcard.mapper;

import com.garageos.modules.jobcard.dto.response.JobCardWorkflowEventResponse;
import com.garageos.modules.jobcard.entity.JobCardWorkflowEvent;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

import java.util.List;

@Mapper(
        componentModel = "spring",
        unmappedTargetPolicy = ReportingPolicy.ERROR
)
public interface JobCardWorkflowEventMapper {

    /** actorName is resolved by the reading service (it is not stored on the event). */
    @Mapping(target = "actorName", ignore = true)
    JobCardWorkflowEventResponse toResponse(JobCardWorkflowEvent event);

    List<JobCardWorkflowEventResponse> toResponse(List<JobCardWorkflowEvent> events);
}
