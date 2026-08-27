package com.learnvlc.auth;

import com.learnvlc.data.Database;
import com.learnvlc.data.ProgressRepository;
import com.learnvlc.data.SyncOutboxRepository;
import com.learnvlc.model.LessonProgress;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SyncCoordinatorTest {
    @Test void pushesPendingChangesAndAcknowledgesThem() throws Exception {
        var home = Files.createTempDirectory("learn-vlc-sync-test");
        var previousHome = System.getProperty("user.home");
        System.setProperty("user.home", home.toString());
        try (var database = new Database()) {
            new ProgressRepository(database, "alice").save(new LessonProgress("focus-introduction-1", "lesson.mp4", 100, 1000));
            var outbox = new SyncOutboxRepository(database);
            var client = new SyncClient() {
                public SyncPushResult push(List<com.learnvlc.model.SyncChange> changes) { return new SyncPushResult(changes.stream().map(com.learnvlc.model.SyncChange::id).toList()); }
                public SyncPullResult pull(String cursor, int limit) { return new SyncPullResult(List.of(), cursor); }
            };
            var coordinator = new SyncCoordinator(outbox, client, "alice");
            assertEquals(1, coordinator.pushPending(50));
            assertEquals(0, outbox.pendingCount("alice"));
        } finally {
            System.setProperty("user.home", previousHome);
            try (var files = Files.walk(home)) {
                files.sorted(java.util.Comparator.reverseOrder()).forEach(path -> { try { Files.deleteIfExists(path); } catch (Exception ignored) { } });
            }
        }
    }
}
