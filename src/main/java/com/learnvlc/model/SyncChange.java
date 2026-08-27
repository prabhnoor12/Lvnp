package com.learnvlc.model;

import java.time.Instant;

/** A durable local change waiting to be sent to the school sync service. */
public record SyncChange(String id, String userId, String entityType, String entityId,
                         String operation, String payload, Instant createdAt,
                         int attempts, String lastError) {
    public SyncChange {
        if (id == null || id.isBlank()) throw new IllegalArgumentException("Sync change ID is required");
        if (userId == null || userId.isBlank()) throw new IllegalArgumentException("Sync change user ID is required");
        if (entityType == null || entityType.isBlank()) throw new IllegalArgumentException("Sync entity type is required");
        if (entityId == null || entityId.isBlank()) throw new IllegalArgumentException("Sync entity ID is required");
        if (!"UPSERT".equals(operation) && !"DELETE".equals(operation)) throw new IllegalArgumentException("Invalid sync operation");
        payload = payload == null ? "" : payload;
        createdAt = createdAt == null ? Instant.EPOCH : createdAt;
    }
}
