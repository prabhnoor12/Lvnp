# Learn VLC synchronization contract

The desktop application is offline-first. It writes learning data locally and places each user-scoped change in `sync_outbox`. A hosted school service can synchronize those changes through an authenticated API.

## Authentication

Requests use a short-lived school identity access token:

```http
Authorization: Bearer <access-token>
```

The server must derive `user_id` and `school_id` from the token. Client-supplied identity fields are for correlation only and must not be trusted for authorization.

## Push

```http
POST /v1/sync/push
Content-Type: application/json
```

```json
{
  "changes": [
    {
      "id": "local-change-id",
      "userId": "user-id",
      "entityType": "LESSON_PROGRESS",
      "entityId": "lesson-id",
      "operation": "UPSERT",
      "payload": "video.mp4|12000|90000",
      "createdAt": "2026-08-25T12:00:00Z"
    }
  ]
}
```

The server validates tenant membership and returns only accepted IDs:

```json
{ "acknowledgedIds": ["local-change-id"] }
```

Unacknowledged changes remain pending and are retried. The endpoint should be idempotent by `(user_id, change_id)`.

## Pull

```http
GET /v1/sync/pull?limit=100&cursor=<cursor>
```

```json
{
  "changes": [],
  "nextCursor": "opaque-cursor"
}
```

Only changes visible to the authenticated user and school are returned. The client applies them transactionally and stores the cursor after successful application.

The client keeps a separate pull cursor and applied-change ledger for each local user. The server must return a stable change `id`; repeated delivery of the same change is expected and must be safe.

## Conflict rules

- Progress: keep the greatest valid `position_ms`; retain the latest compatible video path and duration.
- Notes/bookmarks: merge by stable entity ID; deletes win over older updates.
- Quiz attempts/watch events: append idempotently by event ID. The client records applied remote IDs transactionally before acknowledging the pull batch.
- Completion: completion is monotonic and should not be removed by an older device.
- Grades/feedback: server-authoritative, versioned, and audited.
- Course content: synchronize published course versions, never mutable course folders.

## School and SSO boundary

The service should map the SSO `tenant` claim to `school_id`, map directory groups to `STUDENT`, `TEACHER`, or `ADMIN`, and provision users on first login. Classroom roles remain separate from global roles. OIDC is the first recommended adapter; SAML can use the same `SsoProvider` interface.

## Deployment requirements

- HTTPS only, with token expiry and refresh handled by the identity provider.
- Per-school authorization on every classroom, course, grade, and analytics query.
- Audit events for role changes, grading, exports, sync rejection, and course publishing.
- Encrypted server storage and school-configurable retention/deletion policies.
- A school-owned API endpoint and tenant configuration are still required; this repository provides the client, local outbox, and apply boundary, not the hosted server itself.
