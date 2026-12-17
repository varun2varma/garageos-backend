package com.garageos.modules.settlement.repository;

import com.garageos.modules.settlement.entity.PlatformPayout;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface PlatformPayoutRepository extends JpaRepository<PlatformPayout, Long> {

    List<PlatformPayout> findBySettlementIdIn(Collection<Long> settlementIds);

    boolean existsBySettlementId(Long settlementId);
}
