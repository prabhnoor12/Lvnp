# Learn VLC authentication and RBAC

Learn VLC now has a local authentication provider with a replaceable service boundary for future school SSO or a hosted API.

## Security behavior

- Plaintext passwords are never stored. Passwords are represented by PBKDF2-HMAC-SHA256 hashes with a random 128-bit salt and 600,000 iterations.
- Passwords must be at least 12 characters and contain uppercase, lowercase, and numeric characters.
- Five failed attempts trigger a 15-minute account lockout.
- Sessions are memory-only and expire after 30 minutes of inactivity or 8 hours maximum.
- Login success, failure, and lockout events are recorded in `auth_audit`.
- SQL access uses prepared statements.
- Sign out invalidates the in-memory session and closes the application.

## Roles

| Role | Capabilities |
|---|---|
| Student | View library and play lessons |
| Teacher | Student capabilities plus author courses, view analytics, and export library |
| Admin | All permissions, including settings, restore, and user management |

The first launch requires creating the initial administrator. Administrators can create additional accounts from Settings.

Classroom roles are separate from global account roles. A classroom owner can add Teachers, Assistants, and Observers. Teachers and Assistants can create assignments, post announcements, and grade; Observers are read-only. Only the owner can manage the teaching team, and assistants have no ownership-transfer or class-delete capability.

## Important deployment boundary

Learning progress, notes, bookmarks, quiz attempts, completions, watch events, and analytics aggregates are scoped to the authenticated local user. A local database can therefore serve multiple accounts without exposing one user’s learning history to another.

The application also includes an authenticated synchronization client boundary. Configure `LEARN_VLC_SYNC_ENDPOINT` and `LEARN_VLC_SYNC_TOKEN` (or the equivalent `learnvlc.sync.endpoint` and `learnvlc.sync.token` JVM properties) to enable periodic push/pull synchronization. The endpoint must be HTTPS and implement the contract in [SYNC_API.md](SYNC_API.md).

SSO adapters can use `SsoLoginStateStore` for five-minute, single-use state values bound to the configured HTTPS redirect URI. Provider adapters must validate that state before exchanging an authorization code and must return a tenant-scoped `SsoIdentity`.

This repository does not include a hosted identity provider adapter or school sync server. Production SSO still requires an OIDC/SAML adapter, tenant provisioning, token refresh, and a school-owned API deployment.
