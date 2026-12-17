package com.garageos.modules.inventory.service.impl;

import com.garageos.core.enums.identity.RoleCode;
import com.garageos.core.exception.BusinessException;
import com.garageos.core.security.GarageScope;
import com.garageos.modules.identity.security.principal.GarageUserPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Garage scope for inventory reads, following the owner-dashboard convention: an explicit {@code garageId} (checked
 * by {@link GarageScope}), or {@code allGarages=true} for an OWNER (every garage they hold), else the caller's own.
 */
@Component
@RequiredArgsConstructor
public class InventoryScopeResolver {

    private final GarageScope garageScope;

    public List<Long> resolve(Long garageId, boolean allGarages) {

        GarageUserPrincipal principal = garageScope.principal();

        if (allGarages && garageId == null) {

            if (!garageScope.hasRole(principal, RoleCode.OWNER)) {
                throw new BusinessException("Only an owner can view all garages together.");
            }

            List<Long> ids = garageScope.allowedGarageIds(principal).stream().sorted().toList();

            if (ids.isEmpty()) {
                throw new BusinessException("No garage context for this account.");
            }

            return ids;
        }

        return List.of(garageScope.resolveGarageId(principal, garageId));
    }
}
