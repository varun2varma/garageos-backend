package com.garageos.modules.jobcard.repository;

import com.garageos.modules.jobcard.entity.JobCardWorkflowEvent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface JobCardWorkflowEventRepository extends JpaRepository<JobCardWorkflowEvent, Long> {

    List<JobCardWorkflowEvent> findByJobCardIdOrderByIdAsc(Long jobCardId);
}
