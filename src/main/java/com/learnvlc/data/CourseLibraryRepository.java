package com.learnvlc.data;

import com.learnvlc.model.Course;
import com.learnvlc.model.Lesson;
import com.learnvlc.model.Module;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Reads and updates the Course -> Module -> Lesson library. */
public final class CourseLibraryRepository {
    private final Database database;
    private final String userId;

    public CourseLibraryRepository(Database database) { this(database, "legacy-user"); }
    public CourseLibraryRepository(Database database, String userId) { this.database = database; this.userId = requireUser(userId); }

    public List<Course> courses() throws SQLException {
        List<Course> result = new ArrayList<>();
        try (var statement = database.connection().prepareStatement("SELECT id, title, description FROM courses ORDER BY title");
             var rows = statement.executeQuery()) {
            while (rows.next()) result.add(new Course(rows.getString(1), rows.getString(2), rows.getString(3)));
        }
        return result;
    }

    public List<Module> modules(String courseId) throws SQLException {
        List<Module> result = new ArrayList<>();
        try (var statement = database.connection().prepareStatement("SELECT id, course_id, title, sort_order FROM modules WHERE course_id=? ORDER BY sort_order")) {
            statement.setString(1, courseId);
            try (var rows = statement.executeQuery()) { while (rows.next()) result.add(new Module(rows.getString(1), rows.getString(2), rows.getString(3), rows.getInt(4))); }
        }
        return result;
    }

    public List<Lesson> lessons(String moduleId) throws SQLException {
        List<Lesson> result = new ArrayList<>();
        try (var statement = database.connection().prepareStatement("SELECT id, module_id, title, video_path, sort_order FROM lessons WHERE module_id=? ORDER BY sort_order")) {
            statement.setString(1, moduleId);
            try (var rows = statement.executeQuery()) { while (rows.next()) result.add(new Lesson(rows.getString(1), rows.getString(2), rows.getString(3), rows.getString(4), rows.getInt(5))); }
        }
        return result;
    }

    public void setVideoPath(String lessonId, String videoPath) throws SQLException {
        try (var statement = database.connection().prepareStatement("UPDATE lessons SET video_path=? WHERE id=?")) {
            statement.setString(1, videoPath); statement.setString(2, lessonId); statement.executeUpdate();
        }
    }

    public int courseProgressPercent(String courseId) throws SQLException {
        String sql = """
            SELECT COALESCE(ROUND(AVG(CASE WHEN p.duration_ms > 0
                THEN MIN(100.0, p.position_ms * 100.0 / p.duration_ms) ELSE 0 END)), 0)
            FROM lessons l JOIN modules m ON m.id=l.module_id
            LEFT JOIN lesson_progress p ON p.lesson_id=l.id AND p.user_id=?
            WHERE m.course_id=?
            """;
        try (var statement = database.connection().prepareStatement(sql)) {
            statement.setString(1, userId); statement.setString(2, courseId);
            try (var rows = statement.executeQuery()) { return rows.next() ? rows.getInt(1) : 0; }
        }
    }

    public int courseQuizProgressPercent(String courseId) throws SQLException {
        String sql = """
            SELECT COALESCE(ROUND(100.0 * COUNT(DISTINCT CASE WHEN a.correct=1 THEN q.id END)
                / NULLIF(COUNT(DISTINCT q.id), 0)), 0)
            FROM quiz_questions q
            JOIN lessons l ON l.id=q.lesson_id
            JOIN modules m ON m.id=l.module_id
            LEFT JOIN quiz_attempts a ON a.question_id=q.id AND a.user_id=?
            WHERE m.course_id=?
            """;
        try (var statement = database.connection().prepareStatement(sql)) {
            statement.setString(1, userId); statement.setString(2, courseId);
            try (var rows = statement.executeQuery()) { return rows.next() ? rows.getInt(1) : 0; }
        }
    }

    public String createCourse(String title, String description) throws SQLException {
        if (title == null || title.isBlank()) throw new IllegalArgumentException("Course title is required");
        String id = UUID.randomUUID().toString();
        try (var statement = database.connection().prepareStatement("INSERT INTO courses (id, title, description) VALUES (?, ?, ?)")) {
            statement.setString(1, id); statement.setString(2, title); statement.setString(3, description == null ? "" : description);
            statement.executeUpdate();
        }
        return id;
    }

    public String createModule(String courseId, String title, int sortOrder) throws SQLException {
        if (courseId == null || courseId.isBlank()) throw new IllegalArgumentException("Course ID is required");
        if (title == null || title.isBlank()) throw new IllegalArgumentException("Module title is required");
        String id = UUID.randomUUID().toString();
        try (var statement = database.connection().prepareStatement("INSERT INTO modules (id, course_id, title, sort_order) VALUES (?, ?, ?, ?)")) {
            statement.setString(1, id); statement.setString(2, courseId); statement.setString(3, title); statement.setInt(4, sortOrder);
            statement.executeUpdate();
        }
        return id;
    }

    public String createLesson(String moduleId, String title, String videoPath, int sortOrder) throws SQLException {
        if (moduleId == null || moduleId.isBlank()) throw new IllegalArgumentException("Module ID is required");
        if (title == null || title.isBlank()) throw new IllegalArgumentException("Lesson title is required");
        if (videoPath == null || videoPath.isBlank()) throw new IllegalArgumentException("Lesson video is required");
        String id = UUID.randomUUID().toString();
        try (var statement = database.connection().prepareStatement(
                "INSERT INTO lessons (id, module_id, title, video_path, sort_order) VALUES (?, ?, ?, ?, ?)")) {
            statement.setString(1, id); statement.setString(2, moduleId); statement.setString(3, title);
            statement.setString(4, videoPath); statement.setInt(5, sortOrder); statement.executeUpdate();
        }
        return id;
    }

    private static String requireUser(String userId) {
        if (userId == null || userId.isBlank()) throw new IllegalArgumentException("User ID is required");
        return userId;
    }
}
