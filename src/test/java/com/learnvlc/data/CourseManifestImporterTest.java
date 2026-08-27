package com.learnvlc.data;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CourseManifestImporterTest {
    @Test void importsManifestAssetsAndQuizQuestions() throws Exception {
        var home = Files.createTempDirectory("learn-vlc-manifest-test");
        var previousHome = System.getProperty("user.home");
        System.setProperty("user.home", home.toString());
        try (var database = new Database()) {
            var folder = Files.createDirectories(home.resolve("course"));
            Files.writeString(folder.resolve("lesson.mp4"), "placeholder");
            Files.writeString(folder.resolve("lesson.vtt"), "WEBVTT\n\n00:00:00.000 --> 00:00:01.000\nWelcome\n");
            Files.writeString(folder.resolve("course.json"), """
                {
                  "title": "Manifest Course",
                  "description": "A test course",
                  "modules": [{
                    "title": "Module 1",
                    "lessons": [{
                      "title": "Lesson 1",
                      "video": "lesson.mp4",
                      "transcript": "lesson.vtt",
                      "questions": [{"prompt":"Ready?","options":["Yes","No","Maybe"],"correctOption":0}]
                    }]
                  }]
                }
                """);
            var library = new CourseLibraryRepository(database);
            var importer = new CourseManifestImporter(library, new TranscriptRepository(database), new QuizRepository(database));
            var preview = importer.preview(folder.resolve("course.json"));
            assertEquals("Manifest Course", preview.title());
            assertEquals(1, preview.lessonCount());
            assertEquals(1, preview.transcriptCount());
            assertEquals(1, preview.questionCount());
            String courseId = importer.importManifest(folder.resolve("course.json"));
            String moduleId = library.modules(courseId).getFirst().id();
            String lessonId = library.lessons(moduleId).getFirst().id();
            assertEquals(1, new TranscriptRepository(database).find(lessonId).size());
            assertEquals(1, new QuizRepository(database).questions(lessonId).size());
        } finally {
            System.setProperty("user.home", previousHome);
            try (var files = Files.walk(home)) {
                files.sorted(java.util.Comparator.reverseOrder()).forEach(path -> {
                    try { Files.deleteIfExists(path); } catch (Exception ignored) { }
                });
            }
        }
    }

    @Test void rejectsManifestWithMissingVideo() throws Exception {
        var folder = Files.createTempDirectory("learn-vlc-invalid-manifest");
        try {
            Files.writeString(folder.resolve("course.json"), """
                {"title":"Invalid","modules":[{"title":"Module","lessons":[{"title":"Lesson","video":"missing.mp4"}]}]}
                """);
            var home = Files.createTempDirectory("learn-vlc-invalid-db");
            var previousHome = System.getProperty("user.home");
            System.setProperty("user.home", home.toString());
            try (var database = new Database()) {
                var library = new CourseLibraryRepository(database);
                assertThrows(Exception.class, () -> new CourseManifestImporter(library, new TranscriptRepository(database), new QuizRepository(database))
                        .importManifest(folder.resolve("course.json")));
            } finally { System.setProperty("user.home", previousHome); }
        } finally {
            try (var files = Files.walk(folder)) {
                files.sorted(java.util.Comparator.reverseOrder()).forEach(path -> {
                    try { Files.deleteIfExists(path); } catch (Exception ignored) { }
                });
            }
        }
    }
}
