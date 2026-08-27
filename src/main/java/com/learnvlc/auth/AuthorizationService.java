package com.learnvlc.auth;

/** Enforces permissions at service boundaries as well as in the UI. */
public final class AuthorizationService {
    private AuthSession session;

    public void setSession(AuthSession session) { this.session = session; }

    public boolean allowed(Permission permission) {
        return session != null && session.isValid() && RolePermissions.allows(session.roles(), permission);
    }

    public void require(Permission permission) {
        if (!allowed(permission)) throw new SecurityException("Permission denied: " + permission);
        session.touch();
    }

    public AuthSession session() { return session; }
}
