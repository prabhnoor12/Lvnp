package com.learnvlc.auth;

import com.learnvlc.data.SyncOutboxRepository;
import com.learnvlc.data.SyncChangeApplier;
import com.learnvlc.model.SyncChange;

import java.util.List;

/** Drains local changes and exposes pulled changes for an application-level applier. */
public final class SyncCoordinator {
    private final SyncOutboxRepository outbox;
    private final SyncClient client;
    private final String userId;

    public SyncCoordinator(SyncOutboxRepository outbox, SyncClient client, String userId) {
        this.outbox = outbox; this.client = client;
        if (userId == null || userId.isBlank()) throw new IllegalArgumentException("User ID is required");
        this.userId = userId;
    }

    public int pushPending(int batchSize) throws Exception {
        List<SyncChange> pending = outbox.pending(userId, batchSize);
        if (pending.isEmpty()) return 0;
        try {
            int acknowledged = 0;
            for (String id : client.push(pending).acknowledgedIds()) {
                outbox.markSynced(id); acknowledged++;
            }
            return acknowledged;
        } catch (Exception e) {
            for (SyncChange change : pending) outbox.markFailed(change.id(), e.getMessage());
            throw e;
        }
    }

    public SyncClient.SyncPullResult pull(String cursor, int batchSize) throws Exception {
        return client.pull(cursor, batchSize);
    }

    public SyncClient.SyncPullResult pullAndApply(String cursor, int batchSize, SyncChangeApplier applier) throws Exception {
        SyncClient.SyncPullResult result = client.pull(cursor, batchSize);
        for (var change : result.changes()) applier.apply(change);
        return result;
    }
}
