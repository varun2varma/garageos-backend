package com.garageos.modules.employee.service;

import com.garageos.core.enums.identity.RoleCode;
import com.garageos.modules.identity.entity.User;

import java.util.Collection;
import java.util.List;
import java.util.Set;

/** Role and name presentation shared by the people and attendance endpoints. */
public final class StaffRoles {

    private StaffRoles() {
    }

    /** Identity / customer / platform roles are not garage staff roles and are never shown or counted. */
    private static final Set<String> HIDDEN = Set.of(
            RoleCode.USER.name(), RoleCode.CUSTOMER.name(), RoleCode.SUPER_ADMIN.name());

    public static List<String> visible(Collection<String> roles) {
        if (roles == null) {
            return List.of();
        }
        return roles.stream().filter(r -> r != null && !HIDDEN.contains(r)).distinct().sorted().toList();
    }

    public static String name(User user) {
        if (user == null) {
            return "Employee";
        }
        String first = user.getFirstName() == null ? "" : user.getFirstName().trim();
        String last = user.getLastName() == null ? "" : user.getLastName().trim();
        String full = (first + " " + last).trim();
        if (!full.isEmpty()) {
            return full;
        }
        return user.getUsername() != null && !user.getUsername().isBlank()
                ? user.getUsername()
                : "Employee #" + user.getId();
    }
}
