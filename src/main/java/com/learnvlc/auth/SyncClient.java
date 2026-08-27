package com.learnvlc.auth;

import com.learnvlc.model.SyncChange;

import java.util.List;

/** Authenticated transport contract for pushing and pulling school changes. */
public interface SyncClient {
    SyncPushResult push(List<SyncChange> changes) throws Exception;
    SyncPullResult pull(String cursor, int limit) throws Exception;

    record SyncPushResult(List<String> acknowledgedIds) {
        public SyncPushResult { acknowledgedIds = acknowledgedIds == null ? List.of() : List.copyOf(acknowledgedIds); }
    }

    record SyncPullResult(List<SyncChange> changes, String nextCursor) {
        public SyncPullResult { changes = changes == null ? List.of() : List.copyOf(changes); }
    }
}
