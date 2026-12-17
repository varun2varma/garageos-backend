package com.garageos.modules.settlement.repository;

import com.garageos.modules.settlement.entity.PlatformSettlement;
import com.garageos.modules.settlement.entity.SettlementStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;

public interface PlatformSettlementRepository extends JpaRepository<PlatformSettlement, Long> {

    boolean existsByPaymentId(Long paymentId);

    @Query("select s from PlatformSettlement s where (:status is null or s.status = :status)"
            + " and (:garageId is null or s.garageId = :garageId) order by s.paidAt desc, s.id desc")
    Page<PlatformSettlement> search(@Param("status") SettlementStatus status, @Param("garageId") Long garageId,
                                    Pageable pageable);

    @Query("select s from PlatformSettlement s where s.garageId in :garageIds order by s.paidAt desc, s.id desc")
    Page<PlatformSettlement> findForGarages(@Param("garageIds") Collection<Long> garageIds, Pageable pageable);

    @Query("select s.status, count(s), coalesce(sum(s.grossAmountMinor), 0), coalesce(sum(s.platformFeeMinor), 0),"
            + " coalesce(sum(s.netPayableMinor), 0) from PlatformSettlement s"
            + " where (:garageId is null or s.garageId = :garageId) group by s.status")
    java.util.List<Object[]> totalsByStatus(@Param("garageId") Long garageId);

    @Query("select s.status, count(s), coalesce(sum(s.grossAmountMinor), 0), coalesce(sum(s.platformFeeMinor), 0),"
            + " coalesce(sum(s.netPayableMinor), 0) from PlatformSettlement s"
            + " where s.garageId in :garageIds group by s.status")
    java.util.List<Object[]> totalsByStatusForGarages(@Param("garageIds") Collection<Long> garageIds);
}
