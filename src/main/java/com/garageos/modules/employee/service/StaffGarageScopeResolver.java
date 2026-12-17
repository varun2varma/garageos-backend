package com.garageos.modules.employee.service;

import com.garageos.core.exception.BusinessException;
import com.garageos.core.exception.ResourceNotFoundException;
import com.garageos.core.security.GarageScope;
import com.garageos.modules.identity.security.principal.GarageUserPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * Which garage(s) an OWNER / MANAGER people or attendance request covers, following the owner dashboard's
 * {@code garageId} / {@code allGarages} convention but resolved only through {@link GarageScope}'s membership model
 * (never the platform-administrator bypass, never trusting the client):
 * <ul>
 *   <li>{@code garageId}: that garage, if the caller is a member of it (an owner's ACTIVE garages, or the
 *       caller's own garage); otherwise not found.</li>
 *   <li>{@code allGarages}: every garage the caller may see (for an owner, every ACTIVE garage; for a manager, still
 *       only their own garage).</li>
 *   <li>neither: the caller's own garage; an owner without one falls back to all of their garages.</li>
 * </ul>
 */
@Component
@RequiredArgsConstructor
public class StaffGarageScopeResolver {

    private final GarageScope garageScope;

    public List<Long> resolve(GarageUserPrincipal principal, Long requestedGarageId, boolean allGarages) {

        if (principal == null) {
            throw new BusinessException("Authenticated garage user context is required.");
        }

        if (requestedGarageId != null) {
            if (!GarageScope.isMemberOfGarage(garageScope, principal, requestedGarageId)) {
                throw new ResourceNotFoundException("Garage not found.");
            }
            return List.of(requestedGarageId);
        }

        if (!allGarages && principal.getGarageId() != null) {
            return List.of(principal.getGarageId());
        }

        Set<Long> ids = new TreeSet<>(garageScope.allowedGarageIds(principal));

        if (ids.isEmpty()) {
            throw new BusinessException("No garage context for this account.");
        }

        return List.copyOf(ids);
    }

    /** True when the caller may act on data of this one garage (membership model, no admin bypass). */
    public boolean isMember(GarageUserPrincipal principal, Long garageId) {
        return GarageScope.isMemberOfGarage(garageScope, principal, garageId);
    }
}
