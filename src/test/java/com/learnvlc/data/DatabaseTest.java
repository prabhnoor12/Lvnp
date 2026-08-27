package com.learnvlc.data;

import com.learnvlc.model.LessonProgress;
import com.learnvlc.model.TranscriptCue;
import com.learnvlc.model.SyncChange;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DatabaseTest {
    @Test void seedsLibraryAndRoundTripsProgressAndAnnotations() throws Exception {
        var home = Files.createTempDirectory("learn-vlc-test");
        var previousHome = System.getProperty("user.home");
        System.setProperty("user.home", home.toString());
        try (var database = new Database()) {
            var library = new CourseLibraryRepository(database);
            var lesson = library.lessons("focus-module-1").getFirst();
            var progress = new ProgressRepository(database);
            progress.save(new LessonProgress(lesson.id(), "lesson.mp4", 1200, 5000));
            assertEquals(1200, progress.find(lesson.id()).orElseThrow().positionMs());

            var annotations = new LessonAnnotationRepository(database);
            var bookmarkId = annotations.addBookmark(lesson.id(), 2000, "Key idea");
            annotations.addNote(lesson.id(), 1500, "Review this section");
            assertEquals(1, annotations.bookmarks(lesson.id()).size());
            assertEquals(bookmarkId, annotations.bookmarks(lesson.id()).getFirst().id());
            assertEquals("Review this section", annotations.notes(lesson.id()).getFirst().text());
            annotations.deleteBookmark(bookmarkId);
            assertTrue(annotations.bookmarks(lesson.id()).isEmpty());

            var transcripts = new TranscriptRepository(database);
            transcripts.replace(lesson.id(), java.util.List.of(new TranscriptCue(0, 1500, "Welcome")));
            assertEquals("Welcome", transcripts.find(lesson.id()).getFirst().text());

            var importedCourse = library.createCourse("Imported course", "Test import");
            var importedModule = library.createModule(importedCourse, "Module 1", 1);
            library.createLesson(importedModule, "Lesson 1", "C:\\lesson.mp4", 1);
            assertEquals("Lesson 1", library.lessons(importedModule).getFirst().title());
        } finally {
            System.setProperty("user.home", previousHome);
            try (var files = Files.walk(home)) {
                files.sorted(java.util.Comparator.reverseOrder()).forEach(path -> {
                    try { Files.deleteIfExists(path); } catch (Exception ignored) { }
                });
            }
        }
    }

    @Test void learningDataIsScopedToUserAndQueuedForSync() throws Exception {
        var home = Files.createTempDirectory("learn-vlc-scope-test");
        var previousHome = System.getProperty("user.home");
        System.setProperty("user.home", home.toString());
        try (var database = new Database()) {
            var lesson = new CourseLibraryRepository(database).lessons("focus-module-1").getFirst();
            var aliceProgress = new ProgressRepository(database, "alice");
            var bobProgress = new ProgressRepository(database, "bob");
            aliceProgress.save(new LessonProgress(lesson.id(), "alice.mp4", 1200, 5000));
            assertEquals(1200, aliceProgress.find(lesson.id()).orElseThrow().positionMs());
            assertTrue(bobProgress.find(lesson.id()).isEmpty());
            assertEquals(24, new CourseLibraryRepository(database, "alice").courseProgressPercent("focus-course"));
            assertEquals(0, new CourseLibraryRepository(database, "bob").courseProgressPercent("focus-course"));

            var aliceNotes = new LessonAnnotationRepository(database, "alice");
            var bobNotes = new LessonAnnotationRepository(database, "bob");
            aliceNotes.addNote(lesson.id(), 1000, "Private note");
            assertEquals(1, aliceNotes.notes(lesson.id()).size());
            assertTrue(bobNotes.notes(lesson.id()).isEmpty());

            var outbox = new SyncOutboxRepository(database);
            assertTrue(outbox.pendingCount("alice") >= 2);
            assertEquals(0, outbox.pendingCount("bob"));

            new LocalSyncChangeApplier(database, "alice").apply(new SyncChange(
                    "remote-1", "alice", "LESSON_PROGRESS", lesson.id(), "UPSERT", "remote.mp4|2000|5000", Instant.now(), 0, null));
            assertEquals(2000, aliceProgress.find(lesson.id()).orElseThrow().positionMs());
            var question = new QuizRepository(database, "alice").questions(lesson.id()).getFirst();
            var remoteAttempt = new SyncChange("remote-attempt", "alice", "QUIZ_ATTEMPT", String.valueOf(question.id()), "UPSERT", "1|false", Instant.now(), 0, null);
            var applier = new LocalSyncChangeApplier(database, "alice");
            applier.apply(remoteAttempt);
            applier.apply(remoteAttempt);
            try (var statement = database.connection().prepareStatement("SELECT COUNT(*) FROM quiz_attempts WHERE user_id='alice' AND question_id=?")) {
                statement.setLong(1, question.id());
                try (var rows = statement.executeQuery()) { assertTrue(rows.next()); assertEquals(1, rows.getInt(1)); }
            }
            new PrivacyRepository(database).deleteOwnLearningData("alice");
            assertTrue(aliceProgress.find(lesson.id()).isEmpty());
            assertTrue(bobProgress.find(lesson.id()).isEmpty());
            try (var statement = database.connection().prepareStatement("SELECT COUNT(*) FROM sync_applied_changes WHERE user_id='alice'")) {
                try (var rows = statement.executeQuery()) { assertTrue(rows.next()); assertEquals(0, rows.getInt(1)); }
            }
        } finally {
            System.setProperty("user.home", previousHome);
            try (var files = Files.walk(home)) {
                files.sorted(java.util.Comparator.reverseOrder()).forEach(path -> {
                    try { Files.deleteIfExists(path); } catch (Exception ignored) { }
                });
            }
        }
    }
}
