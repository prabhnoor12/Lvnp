package com.learnvlc.auth;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Maps school directory groups to Learn VLC global roles. */
public final class SsoRoleMapper {
    private final Map<Role, Set<String>> groupsByRole = new EnumMap<>(Role.class);

    public SsoRoleMapper(Map<Role, Set<String>> groupsByRole) {
        if (groupsByRole != null) groupsByRole.forEach((role, groups) ->
                this.groupsByRole.put(role, groups == null ? Set.of() : groups.stream().map(SsoRoleMapper::normalise).collect(java.util.stream.Collectors.toUnmodifiableSet())));
    }

    public Set<Role> rolesFor(Set<String> groups) {
        Set<String> normalised = groups == null ? Set.of() : groups.stream().map(SsoRoleMapper::normalise).collect(java.util.stream.Collectors.toSet());
        EnumSet<Role> result = EnumSet.noneOf(Role.class);
        groupsByRole.forEach((role, configuredGroups) -> {
            if (configuredGroups.stream().anyMatch(normalised::contains)) result.add(role);
        });
        if (result.isEmpty()) result.add(Role.STUDENT);
        return Set.copyOf(result);
    }

    private static String normalise(String value) { return value == null ? "" : value.trim().toLowerCase(Locale.ROOT); }
}
