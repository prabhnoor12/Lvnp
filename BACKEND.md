# Hosted tenant backend

The repository now includes a small hosted service for the desktop client's existing sync contract.

It provides:

- HTTPS-ready bearer-token authentication at the application boundary.
- Server-owned `tenantId` and `userId` resolution; client identity fields cannot change tenancy.
- Tenant-scoped users and token records.
- Idempotent `POST /v1/sync/push` keyed by `(tenant_id, change_id)`.
- Tenant-and-user-scoped `GET /v1/sync/pull` with opaque cursors.
- SQLite WAL persistence suitable for local development or a single-node pilot.
- `GET /health` for deployment probes.
- Tenant-scoped course media at `PUT/GET/DELETE /v1/media/{mediaId}` with SHA-256 metadata, content-size limits, and teacher/admin write access.
- Per-node request limiting with `X-RateLimit-*`, `Retry-After`, and HTTP 429 responses.
- Append-only `audit_events` records for authentication, sync, media, denied requests, and rate-limit rejections.
- Tenant admin APIs for user provisioning, role changes, short-lived access-token issuance, and token revocation.

This is the first hosted slice, not a finished school SaaS deployment. Put TLS, a reverse proxy, secret management, backups, monitoring, and a real OIDC provider in front of it before production use. SQLite is intended for development and a small pilot; use a server database adapter before horizontally scaling.

## Run locally

Set a bootstrap token before starting the process. The first start creates the demo tenant, admin user, and token record. The raw token is never stored.

```powershell
$env:LEARN_VLC_BOOTSTRAP_TOKEN = "replace-with-a-long-random-secret"
$env:LEARN_VLC_SERVER_DB = "server-data/learn-vlc-server.db"
$env:LEARN_VLC_SERVER_PORT = "8080"
$env:LEARN_VLC_MEDIA_ROOT = "server-data/media"
$env:LEARN_VLC_MAX_MEDIA_BYTES = "524288000"
$env:LEARN_VLC_REQUESTS_PER_MINUTE = "120"

# Configure either or both OIDC providers.
$env:LEARN_VLC_GOOGLE_ISSUER = "https://accounts.google.com"
$env:LEARN_VLC_GOOGLE_CLIENT_ID = "your-google-client-id"
$env:LEARN_VLC_GOOGLE_CLIENT_SECRET = "your-google-client-secret"
$env:LEARN_VLC_GOOGLE_REDIRECT_URI = "https://learn.example.com/v1/auth/google/callback"
$env:LEARN_VLC_GOOGLE_TENANT = "school-a"

$env:LEARN_VLC_ENTRA_ISSUER = "https://login.microsoftonline.com/your-tenant-id/v2.0"
$env:LEARN_VLC_ENTRA_CLIENT_ID = "your-entra-client-id"
$env:LEARN_VLC_ENTRA_CLIENT_SECRET = "your-entra-client-secret"
$env:LEARN_VLC_ENTRA_REDIRECT_URI = "https://learn.example.com/v1/auth/entra/callback"
$env:LEARN_VLC_ENTRA_TENANT = "school-a"

mvn -s maven-settings.xml package -DskipTests
```

Run `com.learnvlc.server.HostedServer` from the IDE with the same environment. The desktop client can then use:

```text
LEARN_VLC_SYNC_ENDPOINT=https://your-host.example
LEARN_VLC_SYNC_TOKEN=replace-with-a-long-random-secret
```

When launching the server directly, include `--enable-native-access=ALL-UNNAMED --sun-misc-unsafe-memory-access=allow`; `run-server.ps1` applies these flags automatically so SQLite and Java 24 do not emit native-access warnings.

For local HTTP smoke testing only, use `http://127.0.0.1:8080`; the desktop sync client intentionally rejects non-HTTPS endpoints, so local development should use a TLS reverse proxy or a test-only client configuration.

## Contract notes

Push accepts only changes whose `userId` matches the authenticated token. Repeated change IDs are acknowledged safely without duplicate rows. Pull returns only changes from the authenticated user's tenant and user, matching the current local client's user-scoped apply boundary.

Media upload uses `X-Media-Filename`, `Content-Type`, and optional `courseId`/`lessonId` query parameters. Media IDs are path-safe and objects are stored under a tenant-specific directory. Only teachers and admins can upload or delete media; authenticated users can download media from their tenant.

Tenant admins can manage membership with:

- `GET /v1/admin/users`
- `POST /v1/admin/users` with `{ "userId": "teacher-1", "role": "TEACHER" }`
- `DELETE /v1/admin/users/{userId}`
- `POST /v1/admin/tokens` with `{ "userId": "teacher-1", "expiresAt": "2026-09-01T12:00:00Z" }`
- `DELETE /v1/admin/tokens/{tokenId}`

Issued access tokens are returned only once, stored as SHA-256 hashes, and expire within 30 days. Disabling a user revokes all of that user's tokens. The bootstrap token remains an explicit break-glass credential until an admin token is issued and the bootstrap secret is removed from the environment.

OIDC login endpoints are:

- `GET /v1/auth/google/start` and `/v1/auth/google/callback`
- `GET /v1/auth/entra/start` and `/v1/auth/entra/callback`

The callback validates the one-time state and nonce, discovers the provider's token/JWKS endpoints, verifies the RS256 ID-token signature, issuer, audience, nonce, and expiry, then provisions a tenant user. New users receive the configured default role (`STUDENT` unless changed in code/config); existing roles are preserved. The callback returns a Learn VLC API token valid for eight hours. Register the exact callback URL with the provider and place the service behind HTTPS.

The desktop client uses the same hosted endpoint when `LEARN_VLC_SYNC_ENDPOINT` is set: its Google/Microsoft buttons open the system browser, pass a one-time loopback callback, and consume the resulting hosted token for sync. Local username/password login remains available. For a production native-app deployment, add PKCE at the identity boundary and keep the loopback callback bound to localhost only.

Rate limiting is intentionally single-node and in-memory. For multiple instances, move it to a gateway or shared store such as Redis. Audit records are append-only in the server database and deliberately exclude bearer tokens and request bodies.

The next backend milestones are OIDC login and provisioning, tenant/user administration, PostgreSQL support, signed short-lived access tokens, distributed rate limiting, audit export/retention controls, and server-authoritative classroom/grade APIs.
