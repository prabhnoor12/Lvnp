package com.learnvlc.auth;

import com.learnvlc.auth.PasswordHasher.PasswordHash;
import com.learnvlc.data.AuthRepository;
import com.learnvlc.data.ClassroomRepository;
import com.learnvlc.data.CourseLibraryRepository;
import com.learnvlc.data.CourseWorkspaceRepository;
import com.learnvlc.data.Database;
import com.learnvlc.data.QuizRepository;
import com.learnvlc.model.CourseStatus;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SchoolWorkflowTest {
    @Test
    void teacherCanBulkGradeAndReviewAuditedHistory() throws Exception {
        var home = Files.createTempDirectory("learn-vlc-classroom-test");
        String previousHome = System.getProperty("user.home");
        System.setProperty("user.home", home.toString());
        try (var database = new Database()) {
            var auth = new AuthRepository(database);
            auth.createUser("teacher", new PasswordHash("salt", "hash", 1), Role.TEACHER);
            auth.createUser("student1", new PasswordHash("salt", "hash", 1), Role.STUDENT);
            auth.createUser("student2", new PasswordHash("salt", "hash", 1), Role.STUDENT);
            String courseId = new CourseLibraryRepository(database).createCourse("Class course", "Assignments");

            var authorization = new AuthorizationService();
            var teacherSession = new AuthSession(auth.findByUsername("teacher").orElseThrow().id(), "teacher", Set.of(Role.TEACHER));
            authorization.setSession(teacherSession);
            var classrooms = new ClassroomRepository(database);
            var teacherService = new ClassroomService(classrooms, authorization, teacherSession);
            var classroom = teacherService.create("Science 101", courseId);
            String code = classroom.joinCode();
            var student1 = auth.findByUsername("student1").orElseThrow();
            var student2 = auth.findByUsername("student2").orElseThrow();
            classrooms.joinByCode(code, student1.id());
            classrooms.joinByCode(code, student2.id());
            var assignment = teacherService.assign(classroom.id(), "Watch lesson", courseId, null, true);

            teacherService.gradeBulk(assignment.id(), java.util.List.of(student1.id(), student2.id()), 88, "Good work");
            assertEquals(2, teacherService.gradebook(classroom.id()).size());
            assertEquals(88, classrooms.averageScore(classroom.id()));
            assertEquals(1, classrooms.feedbackHistory(assignment.id(), student1.id()).size());
            assertTrue(teacherService.teacherSummary(classroom.id()).contains("average score 88%"));
        } finally {
            System.setProperty("user.home", previousHome);
            deleteTree(home);
        }
    }

    @Test
    void authorCanBuildAndVersionCourseContent() throws Exception {
        var home = Files.createTempDirectory("learn-vlc-authoring-test");
        String previousHome = System.getProperty("user.home");
        System.setProperty("user.home", home.toString());
        try (var database = new Database()) {
            var auth = new AuthRepository(database);
            auth.createUser("author", new PasswordHash("salt", "hash", 1), Role.TEACHER);
            var account = auth.findByUsername("author").orElseThrow();
            var session = new AuthSession(account.id(), account.username(), Set.of(Role.TEACHER));
            var authorization = new AuthorizationService();
            authorization.setSession(session);
            var library = new CourseLibraryRepository(database, account.id());
            var service = new CourseWorkspaceService(new CourseWorkspaceRepository(database), library,
                    new QuizRepository(database, account.id()), authorization, session);
            String courseId = library.createCourse("Authoring course", "Draft description");
            String moduleId = service.createModule(courseId, "Unit 1", 1);
            String lessonId = service.createLesson(moduleId, "Lesson 1", "lesson.mp4", 1);
            assertEquals(1, service.lessons(moduleId).size());
            service.addQuizQuestion(lessonId, 0, "Check", java.util.List.of("A", "B", "C"), 1);
            service.updateMetadata(courseId, "Authoring course v2", "Updated");
            service.setStatus(courseId, CourseStatus.REVIEW);
            assertFalse(service.versions(courseId).isEmpty());
            service.rollback(service.versions(courseId).getLast().id());
            assertTrue(service.versions(courseId).size() >= 2);
        } finally {
            System.setProperty("user.home", previousHome);
            deleteTree(home);
        }
    }

    private static void deleteTree(java.nio.file.Path root) throws Exception {
        try (var files = Files.walk(root)) {
            files.sorted(java.util.Comparator.reverseOrder()).forEach(path -> {
                try { Files.deleteIfExists(path); } catch (Exception ignored) { }
            });
        }
    }
}
