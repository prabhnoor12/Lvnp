package com.learnvlc.auth;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

public final class RolePermissions {
    private static final Map<Role, Set<Permission>> MATRIX = Map.of(
            Role.STUDENT, EnumSet.of(Permission.VIEW_LIBRARY, Permission.PLAY_LESSONS),
            Role.TEACHER, EnumSet.of(Permission.VIEW_LIBRARY, Permission.PLAY_LESSONS,
                    Permission.AUTHOR_COURSES, Permission.GRADE_ASSIGNMENTS, Permission.VIEW_ANALYTICS, Permission.EXPORT_LIBRARY),
            Role.ADMIN, EnumSet.allOf(Permission.class));

    private RolePermissions() { }

    public static boolean allows(Set<Role> roles, Permission permission) {
        return roles.stream().anyMatch(role -> MATRIX.get(role).contains(permission));
    }
}
