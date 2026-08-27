package com.learnvlc.data;

import com.learnvlc.model.SyncChange;

/** Applies an already authenticated remote change to the local user-scoped store. */
public interface SyncChangeApplier {
    void apply(SyncChange change) throws Exception;
}
