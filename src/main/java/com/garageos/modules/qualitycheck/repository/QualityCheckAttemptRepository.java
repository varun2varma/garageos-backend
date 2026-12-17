package com.garageos.modules.qualitycheck.repository;

import com.garageos.modules.qualitycheck.entity.QualityCheckAttempt;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface QualityCheckAttemptRepository extends JpaRepository<QualityCheckAttempt, Long> {

    List<QualityCheckAttempt> findByJobCardIdOrderByAttemptNumberAsc(Long jobCardId);

    long countByJobCardId(Long jobCardId);
}
