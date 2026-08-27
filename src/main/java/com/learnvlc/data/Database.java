package com.learnvlc.data;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

/** Owns the SQLite connection and schema creation. UI code never talks to JDBC directly. */
public final class Database implements AutoCloseable {
    private final Connection connection;

    public Database() throws SQLException {
        try {
            Path directory = Path.of(System.getProperty("user.home"), ".learn-vlc");
            Files.createDirectories(directory);
            Path databaseFile = directory.resolve("learning.db");
            DatabaseBackupService.backup(databaseFile);
            connection = DriverManager.getConnection("jdbc:sqlite:" + databaseFile);
            connection.createStatement().executeUpdate("PRAGMA foreign_keys = ON");
            createSchema();
        } catch (Exception e) {
            throw new SQLException("Could not initialise the Learn VLC database", e);
        }
    }

    public Connection connection() { return connection; }

    public static Path databasePath() {
        return Path.of(System.getProperty("user.home"), ".learn-vlc", "learning.db");
    }

    private void createSchema() throws SQLException {
        try (var statement = connection.createStatement()) {
            statement.executeUpdate("""
                CREATE TABLE IF NOT EXISTS courses (
                    id TEXT PRIMARY KEY, title TEXT NOT NULL, description TEXT NOT NULL DEFAULT ''
                )
                """);
            addCourseColumn("owner_user_id TEXT");
            addCourseColumn("created_by TEXT");
            addCourseColumn("updated_by TEXT");
            addCourseColumn("status TEXT NOT NULL DEFAULT 'DRAFT'");
            addCourseColumn("folder_id TEXT");
            addCourseColumn("version INTEGER NOT NULL DEFAULT 1");
            addCourseColumn("created_at TEXT");
            addCourseColumn("updated_at TEXT");
            statement.executeUpdate("""
                CREATE TABLE IF NOT EXISTS modules (
                    id TEXT PRIMARY KEY, course_id TEXT NOT NULL, title TEXT NOT NULL,
                    sort_order INTEGER NOT NULL DEFAULT 0,
                    FOREIGN KEY(course_id) REFERENCES courses(id) ON DELETE CASCADE
                )
                """);
            statement.executeUpdate("""
                CREATE TABLE IF NOT EXISTS lessons (
                    id TEXT PRIMARY KEY, module_id TEXT NOT NULL, title TEXT NOT NULL,
                    video_path TEXT NOT NULL DEFAULT '', sort_order INTEGER NOT NULL DEFAULT 0,
                    FOREIGN KEY(module_id) REFERENCES modules(id) ON DELETE CASCADE
                )
                """);
            statement.executeUpdate("""
                CREATE TABLE IF NOT EXISTS lesson_progress (
                    user_id TEXT NOT NULL DEFAULT 'legacy-user',
                    lesson_id TEXT NOT NULL,
                    video_path TEXT NOT NULL,
                    position_ms INTEGER NOT NULL DEFAULT 0,
                    duration_ms INTEGER NOT NULL DEFAULT 0,
                    updated_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP,
                    PRIMARY KEY (user_id, lesson_id)
                )
                """);
            statement.executeUpdate("""
                CREATE TABLE IF NOT EXISTS bookmarks (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    user_id TEXT NOT NULL DEFAULT 'legacy-user',
                    lesson_id TEXT NOT NULL,
                    time_ms INTEGER NOT NULL,
                    label TEXT NOT NULL,
                    FOREIGN KEY(lesson_id) REFERENCES lessons(id) ON DELETE CASCADE
                )
                """);
            statement.executeUpdate("CREATE INDEX IF NOT EXISTS idx_bookmarks_lesson_time ON bookmarks(lesson_id, time_ms)");
            statement.executeUpdate("""
                CREATE TABLE IF NOT EXISTS lesson_notes (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    user_id TEXT NOT NULL DEFAULT 'legacy-user',
                    lesson_id TEXT NOT NULL,
                    time_ms INTEGER NOT NULL,
                    text TEXT NOT NULL,
                    FOREIGN KEY(lesson_id) REFERENCES lessons(id) ON DELETE CASCADE
                )
                """);
            statement.executeUpdate("CREATE INDEX IF NOT EXISTS idx_lesson_notes_lesson_time ON lesson_notes(lesson_id, time_ms)");
            statement.executeUpdate("""
                CREATE TABLE IF NOT EXISTS transcript_cues (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    lesson_id TEXT NOT NULL,
                    start_ms INTEGER NOT NULL,
                    end_ms INTEGER NOT NULL,
                    text TEXT NOT NULL,
                    FOREIGN KEY(lesson_id) REFERENCES lessons(id) ON DELETE CASCADE
                )
                """);
            statement.executeUpdate("CREATE INDEX IF NOT EXISTS idx_transcript_cues_lesson_start ON transcript_cues(lesson_id, start_ms)");
            statement.executeUpdate("""
                CREATE TABLE IF NOT EXISTS auth_users (
                    id TEXT PRIMARY KEY,
                    username TEXT NOT NULL UNIQUE COLLATE NOCASE,
                    password_salt TEXT NOT NULL,
                    password_hash TEXT NOT NULL,
                    password_iterations INTEGER NOT NULL,
                    enabled INTEGER NOT NULL DEFAULT 1,
                    failed_attempts INTEGER NOT NULL DEFAULT 0,
                    locked_until TEXT,
                    last_login_at TEXT,
                    created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP
                )
                """);
            statement.executeUpdate("""
                CREATE TABLE IF NOT EXISTS auth_user_roles (
                    user_id TEXT NOT NULL,
                    role TEXT NOT NULL CHECK (role IN ('STUDENT', 'TEACHER', 'ADMIN')),
                    PRIMARY KEY (user_id, role),
                    FOREIGN KEY(user_id) REFERENCES auth_users(id) ON DELETE CASCADE
                )
                """);
            statement.executeUpdate("""
                CREATE TABLE IF NOT EXISTS auth_audit (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    user_id TEXT,
                    event TEXT NOT NULL,
                    success INTEGER NOT NULL,
                    occurred_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP,
                    FOREIGN KEY(user_id) REFERENCES auth_users(id) ON DELETE SET NULL
                )
                """);
            statement.executeUpdate("CREATE INDEX IF NOT EXISTS idx_auth_audit_user_time ON auth_audit(user_id, occurred_at)");
            statement.executeUpdate("""
                CREATE TABLE IF NOT EXISTS classrooms (
                    id TEXT PRIMARY KEY,
                    name TEXT NOT NULL,
                    course_id TEXT NOT NULL,
                    join_code TEXT NOT NULL UNIQUE COLLATE NOCASE,
                    owner_user_id TEXT NOT NULL,
                    created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP,
                    FOREIGN KEY(course_id) REFERENCES courses(id) ON DELETE CASCADE,
                    FOREIGN KEY(owner_user_id) REFERENCES auth_users(id) ON DELETE CASCADE
                )
                """);
            statement.executeUpdate("""
                CREATE TABLE IF NOT EXISTS classroom_members (
                    classroom_id TEXT NOT NULL,
                    user_id TEXT NOT NULL,
                    member_role TEXT NOT NULL CHECK (member_role IN ('OWNER', 'TEACHER', 'ASSISTANT', 'OBSERVER', 'STUDENT')),
                    joined_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP,
                    PRIMARY KEY (classroom_id, user_id),
                    FOREIGN KEY(classroom_id) REFERENCES classrooms(id) ON DELETE CASCADE,
                    FOREIGN KEY(user_id) REFERENCES auth_users(id) ON DELETE CASCADE
                )
                """);
            migrateClassroomMemberRoles();
            statement.executeUpdate("CREATE INDEX IF NOT EXISTS idx_classroom_members_user ON classroom_members(user_id)");
            statement.executeUpdate("""
                CREATE TABLE IF NOT EXISTS course_folders (
                    id TEXT PRIMARY KEY,
                    name TEXT NOT NULL,
                    parent_id TEXT,
                    owner_user_id TEXT,
                    created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP,
                    FOREIGN KEY(parent_id) REFERENCES course_folders(id) ON DELETE CASCADE,
                    FOREIGN KEY(owner_user_id) REFERENCES auth_users(id) ON DELETE SET NULL
                )
                """);
            statement.executeUpdate("""
                CREATE TABLE IF NOT EXISTS course_tags (
                    course_id TEXT NOT NULL,
                    tag TEXT NOT NULL,
                    PRIMARY KEY(course_id, tag),
                    FOREIGN KEY(course_id) REFERENCES courses(id) ON DELETE CASCADE
                )
                """);
            statement.executeUpdate("CREATE INDEX IF NOT EXISTS idx_course_tags_tag ON course_tags(tag)");
            statement.executeUpdate("""
                CREATE TABLE IF NOT EXISTS course_versions (
                    id TEXT PRIMARY KEY,
                    course_id TEXT NOT NULL,
                    version_number INTEGER NOT NULL,
                    title TEXT NOT NULL,
                    description TEXT NOT NULL,
                    status TEXT NOT NULL,
                    folder_id TEXT,
                    tags TEXT NOT NULL DEFAULT '',
                    changed_by TEXT,
                    changed_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP,
                    UNIQUE(course_id, version_number),
                    FOREIGN KEY(course_id) REFERENCES courses(id) ON DELETE CASCADE
                )
                """);
            statement.executeUpdate("CREATE INDEX IF NOT EXISTS idx_course_versions_course ON course_versions(course_id, version_number DESC)");
            statement.executeUpdate("""
                CREATE TABLE IF NOT EXISTS activity_events (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    event_type TEXT NOT NULL,
                    classroom_id TEXT,
                    course_id TEXT,
                    actor_user_id TEXT,
                    target_user_id TEXT,
                    details TEXT NOT NULL DEFAULT '',
                    created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP,
                    FOREIGN KEY(classroom_id) REFERENCES classrooms(id) ON DELETE CASCADE,
                    FOREIGN KEY(course_id) REFERENCES courses(id) ON DELETE CASCADE,
                    FOREIGN KEY(actor_user_id) REFERENCES auth_users(id) ON DELETE SET NULL,
                    FOREIGN KEY(target_user_id) REFERENCES auth_users(id) ON DELETE SET NULL
                )
                """);
            statement.executeUpdate("CREATE INDEX IF NOT EXISTS idx_activity_events_time ON activity_events(created_at DESC)");
            statement.executeUpdate("CREATE INDEX IF NOT EXISTS idx_activity_events_classroom ON activity_events(classroom_id, created_at DESC)");
            statement.executeUpdate("""
                CREATE TABLE IF NOT EXISTS classroom_assignments (
                    id TEXT PRIMARY KEY,
                    classroom_id TEXT NOT NULL,
                    title TEXT NOT NULL,
                    course_id TEXT NOT NULL,
                    due_at TEXT,
                    required INTEGER NOT NULL DEFAULT 1,
                    created_by TEXT NOT NULL,
                    created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP,
                    FOREIGN KEY(classroom_id) REFERENCES classrooms(id) ON DELETE CASCADE,
                    FOREIGN KEY(course_id) REFERENCES courses(id) ON DELETE CASCADE,
                    FOREIGN KEY(created_by) REFERENCES auth_users(id) ON DELETE CASCADE
                )
                """);
            statement.executeUpdate("CREATE INDEX IF NOT EXISTS idx_classroom_assignments_classroom ON classroom_assignments(classroom_id, due_at)");
            statement.executeUpdate("""
                CREATE TABLE IF NOT EXISTS classroom_assignment_progress (
                    assignment_id TEXT NOT NULL,
                    user_id TEXT NOT NULL,
                    completed_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP,
                    PRIMARY KEY (assignment_id, user_id),
                    FOREIGN KEY(assignment_id) REFERENCES classroom_assignments(id) ON DELETE CASCADE,
                    FOREIGN KEY(user_id) REFERENCES auth_users(id) ON DELETE CASCADE
                )
                """);
            statement.executeUpdate("CREATE INDEX IF NOT EXISTS idx_assignment_progress_user ON classroom_assignment_progress(user_id)");
            statement.executeUpdate("""
                CREATE TABLE IF NOT EXISTS classroom_assignment_feedback (
                    assignment_id TEXT NOT NULL,
                    student_id TEXT NOT NULL,
                    score INTEGER,
                    feedback TEXT NOT NULL DEFAULT '',
                    graded_by TEXT NOT NULL,
                    graded_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP,
                    PRIMARY KEY (assignment_id, student_id),
                    CHECK (score IS NULL OR (score >= 0 AND score <= 100)),
                    FOREIGN KEY(assignment_id) REFERENCES classroom_assignments(id) ON DELETE CASCADE,
                    FOREIGN KEY(student_id) REFERENCES auth_users(id) ON DELETE CASCADE,
                    FOREIGN KEY(graded_by) REFERENCES auth_users(id) ON DELETE CASCADE
                )
                """);
            statement.executeUpdate("CREATE INDEX IF NOT EXISTS idx_assignment_feedback_student ON classroom_assignment_feedback(student_id)");
            statement.executeUpdate("""
                CREATE TABLE IF NOT EXISTS classroom_feedback_history (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    assignment_id TEXT NOT NULL,
                    student_id TEXT NOT NULL,
                    previous_score INTEGER,
                    new_score INTEGER,
                    previous_feedback TEXT NOT NULL DEFAULT '',
                    new_feedback TEXT NOT NULL DEFAULT '',
                    changed_by TEXT NOT NULL,
                    changed_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP,
                    FOREIGN KEY(assignment_id) REFERENCES classroom_assignments(id) ON DELETE CASCADE,
                    FOREIGN KEY(student_id) REFERENCES auth_users(id) ON DELETE CASCADE,
                    FOREIGN KEY(changed_by) REFERENCES auth_users(id) ON DELETE CASCADE
                )
                """);
            statement.executeUpdate("CREATE INDEX IF NOT EXISTS idx_feedback_history_assignment_student ON classroom_feedback_history(assignment_id, student_id, changed_at DESC)");
            statement.executeUpdate("""
                CREATE TABLE IF NOT EXISTS classroom_announcements (
                    id TEXT PRIMARY KEY,
                    classroom_id TEXT NOT NULL,
                    title TEXT NOT NULL,
                    body TEXT NOT NULL,
                    created_by TEXT NOT NULL,
                    created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP,
                    FOREIGN KEY(classroom_id) REFERENCES classrooms(id) ON DELETE CASCADE,
                    FOREIGN KEY(created_by) REFERENCES auth_users(id) ON DELETE CASCADE
                )
                """);
            statement.executeUpdate("CREATE INDEX IF NOT EXISTS idx_classroom_announcements_time ON classroom_announcements(classroom_id, created_at DESC)");
            statement.executeUpdate("""
                CREATE TABLE IF NOT EXISTS quiz_questions (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    lesson_id TEXT NOT NULL,
                    time_ms INTEGER NOT NULL DEFAULT 0,
                    prompt TEXT NOT NULL,
                    option_a TEXT NOT NULL,
                    option_b TEXT NOT NULL,
                    option_c TEXT NOT NULL,
                    correct_option INTEGER NOT NULL,
                    FOREIGN KEY(lesson_id) REFERENCES lessons(id) ON DELETE CASCADE
                )
                """);
            statement.executeUpdate("""
                CREATE TABLE IF NOT EXISTS quiz_attempts (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    user_id TEXT NOT NULL DEFAULT 'legacy-user',
                    question_id INTEGER NOT NULL,
                    selected_option INTEGER NOT NULL,
                    correct INTEGER NOT NULL,
                    confidence INTEGER NOT NULL DEFAULT 3,
                    attempted_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP,
                    FOREIGN KEY(question_id) REFERENCES quiz_questions(id) ON DELETE CASCADE
                )
                """);
            statement.executeUpdate("CREATE TABLE IF NOT EXISTS review_schedule (user_id TEXT NOT NULL, question_id INTEGER NOT NULL, due_at TEXT NOT NULL, interval_days INTEGER NOT NULL DEFAULT 1, last_correct INTEGER NOT NULL DEFAULT 0, last_confidence INTEGER NOT NULL DEFAULT 3, updated_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP, PRIMARY KEY(user_id, question_id), FOREIGN KEY(question_id) REFERENCES quiz_questions(id) ON DELETE CASCADE)");
            statement.executeUpdate("CREATE INDEX IF NOT EXISTS idx_review_schedule_due ON review_schedule(user_id, due_at)");
            statement.executeUpdate("CREATE TABLE IF NOT EXISTS lesson_practice (lesson_id TEXT PRIMARY KEY, prompt TEXT NOT NULL, updated_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP, FOREIGN KEY(lesson_id) REFERENCES lessons(id) ON DELETE CASCADE)");
            statement.executeUpdate("CREATE TABLE IF NOT EXISTS practice_submissions (user_id TEXT NOT NULL, lesson_id TEXT NOT NULL, response TEXT NOT NULL, submitted_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP, updated_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP, PRIMARY KEY(user_id, lesson_id), FOREIGN KEY(lesson_id) REFERENCES lessons(id) ON DELETE CASCADE)");
            statement.executeUpdate("CREATE TABLE IF NOT EXISTS practice_feedback (user_id TEXT NOT NULL, lesson_id TEXT NOT NULL, teacher_id TEXT NOT NULL, feedback TEXT NOT NULL, score INTEGER, updated_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP, PRIMARY KEY(user_id, lesson_id), FOREIGN KEY(lesson_id) REFERENCES lessons(id) ON DELETE CASCADE)");
            statement.executeUpdate("""
                CREATE TABLE IF NOT EXISTS lesson_completion (
                    user_id TEXT NOT NULL DEFAULT 'legacy-user',
                    lesson_id TEXT NOT NULL,
                    completed_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP,
                    PRIMARY KEY (user_id, lesson_id),
                    FOREIGN KEY(lesson_id) REFERENCES lessons(id) ON DELETE CASCADE
                )
                """);
            statement.executeUpdate("""
                CREATE TABLE IF NOT EXISTS watch_events (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    user_id TEXT NOT NULL DEFAULT 'legacy-user',
                    lesson_id TEXT NOT NULL,
                    delta_ms INTEGER NOT NULL,
                    recorded_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP,
                    FOREIGN KEY(lesson_id) REFERENCES lessons(id) ON DELETE CASCADE
                )
                """);
            statement.executeUpdate("""
                CREATE TABLE IF NOT EXISTS sync_outbox (
                    id TEXT PRIMARY KEY,
                    user_id TEXT NOT NULL,
                    entity_type TEXT NOT NULL,
                    entity_id TEXT NOT NULL,
                    operation TEXT NOT NULL CHECK (operation IN ('UPSERT', 'DELETE')),
                    payload TEXT NOT NULL DEFAULT '',
                    created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP,
                    attempts INTEGER NOT NULL DEFAULT 0,
                    last_error TEXT,
                    synced_at TEXT
                )
                """);
            statement.executeUpdate("CREATE INDEX IF NOT EXISTS idx_sync_outbox_pending ON sync_outbox(user_id, synced_at, created_at)");
            statement.executeUpdate("""
                CREATE TABLE IF NOT EXISTS sync_applied_changes (
                    user_id TEXT NOT NULL,
                    change_id TEXT NOT NULL,
                    applied_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP,
                    PRIMARY KEY (user_id, change_id)
                )
                """);
            statement.executeUpdate("CREATE INDEX IF NOT EXISTS idx_sync_applied_changes_time ON sync_applied_changes(user_id, applied_at)");
            migrateUserScopedLearningData();
            addTableColumn("quiz_attempts", "confidence INTEGER NOT NULL DEFAULT 3");
            // Always name the columns: the course table is extended by migrations over time.
            statement.executeUpdate("INSERT OR IGNORE INTO courses (id, title, description) VALUES ('focus-course', 'Introduction to Focus', 'Build a distraction-free practice.')");
            statement.executeUpdate("INSERT OR IGNORE INTO modules VALUES ('focus-module-1', 'focus-course', 'Module 1: Foundations', 1)");
            statement.executeUpdate("INSERT OR IGNORE INTO lessons VALUES ('focus-introduction-1', 'focus-module-1', 'Introduction to focused work', '', 1)");
            statement.executeUpdate("""
                INSERT OR IGNORE INTO quiz_questions (id, lesson_id, time_ms, prompt, option_a, option_b, option_c, correct_option)
                VALUES (1, 'focus-introduction-1', 0, 'What is a useful first step before focused work?',
                    'Remove distractions', 'Enable every notification', 'Switch tasks frequently', 0)
                """);
            try { statement.executeUpdate("ALTER TABLE quiz_questions ADD COLUMN time_ms INTEGER NOT NULL DEFAULT 0"); }
            catch (SQLException ignored) { }
        }
    }

    private void addTableColumn(String table, String definition) throws SQLException {
        if (hasColumn(table, definition.substring(0, definition.indexOf(' ')))) return;
        try (var statement = connection.createStatement()) { statement.executeUpdate("ALTER TABLE " + table + " ADD COLUMN " + definition); }
        catch (SQLException ignored) { }
    }

    private void addCourseColumn(String definition) throws SQLException {
        try (var statement = connection.createStatement()) { statement.executeUpdate("ALTER TABLE courses ADD COLUMN " + definition); }
        catch (SQLException ignored) { }
    }

    private void migrateUserScopedLearningData() throws SQLException {
        migrateTable("lesson_progress", """
            CREATE TABLE lesson_progress_new (
                user_id TEXT NOT NULL DEFAULT 'legacy-user', lesson_id TEXT NOT NULL,
                video_path TEXT NOT NULL, position_ms INTEGER NOT NULL DEFAULT 0,
                duration_ms INTEGER NOT NULL DEFAULT 0, updated_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP,
                PRIMARY KEY (user_id, lesson_id)
            )
            """, "INSERT INTO lesson_progress_new (user_id, lesson_id, video_path, position_ms, duration_ms, updated_at) SELECT 'legacy-user', lesson_id, video_path, position_ms, duration_ms, updated_at FROM lesson_progress");
        migrateTable("bookmarks", """
            CREATE TABLE bookmarks_new (
                id INTEGER PRIMARY KEY AUTOINCREMENT, user_id TEXT NOT NULL DEFAULT 'legacy-user',
                lesson_id TEXT NOT NULL, time_ms INTEGER NOT NULL, label TEXT NOT NULL,
                FOREIGN KEY(lesson_id) REFERENCES lessons(id) ON DELETE CASCADE
            )
            """, "INSERT INTO bookmarks_new (id, user_id, lesson_id, time_ms, label) SELECT id, 'legacy-user', lesson_id, time_ms, label FROM bookmarks");
        migrateTable("lesson_notes", """
            CREATE TABLE lesson_notes_new (
                id INTEGER PRIMARY KEY AUTOINCREMENT, user_id TEXT NOT NULL DEFAULT 'legacy-user',
                lesson_id TEXT NOT NULL, time_ms INTEGER NOT NULL, text TEXT NOT NULL,
                FOREIGN KEY(lesson_id) REFERENCES lessons(id) ON DELETE CASCADE
            )
            """, "INSERT INTO lesson_notes_new (id, user_id, lesson_id, time_ms, text) SELECT id, 'legacy-user', lesson_id, time_ms, text FROM lesson_notes");
        migrateTable("quiz_attempts", """
            CREATE TABLE quiz_attempts_new (
                id INTEGER PRIMARY KEY AUTOINCREMENT, user_id TEXT NOT NULL DEFAULT 'legacy-user',
                question_id INTEGER NOT NULL, selected_option INTEGER NOT NULL, correct INTEGER NOT NULL,
                confidence INTEGER NOT NULL DEFAULT 3,
                attempted_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP,
                FOREIGN KEY(question_id) REFERENCES quiz_questions(id) ON DELETE CASCADE
            )
            """, "INSERT INTO quiz_attempts_new (id, user_id, question_id, selected_option, correct, confidence, attempted_at) SELECT id, 'legacy-user', question_id, selected_option, correct, 3, attempted_at FROM quiz_attempts");
        migrateTable("lesson_completion", """
            CREATE TABLE lesson_completion_new (
                user_id TEXT NOT NULL DEFAULT 'legacy-user', lesson_id TEXT NOT NULL,
                completed_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP,
                PRIMARY KEY (user_id, lesson_id), FOREIGN KEY(lesson_id) REFERENCES lessons(id) ON DELETE CASCADE
            )
            """, "INSERT INTO lesson_completion_new (user_id, lesson_id, completed_at) SELECT 'legacy-user', lesson_id, completed_at FROM lesson_completion");
        migrateTable("watch_events", """
            CREATE TABLE watch_events_new (
                id INTEGER PRIMARY KEY AUTOINCREMENT, user_id TEXT NOT NULL DEFAULT 'legacy-user',
                lesson_id TEXT NOT NULL, delta_ms INTEGER NOT NULL,
                recorded_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP,
                FOREIGN KEY(lesson_id) REFERENCES lessons(id) ON DELETE CASCADE
            )
            """, "INSERT INTO watch_events_new (id, user_id, lesson_id, delta_ms, recorded_at) SELECT id, 'legacy-user', lesson_id, delta_ms, recorded_at FROM watch_events");
        try (var statement = connection.createStatement()) {
            statement.executeUpdate("CREATE INDEX IF NOT EXISTS idx_progress_user_lesson ON lesson_progress(user_id, lesson_id)");
            statement.executeUpdate("CREATE INDEX IF NOT EXISTS idx_bookmarks_user_lesson ON bookmarks(user_id, lesson_id, time_ms)");
            statement.executeUpdate("CREATE INDEX IF NOT EXISTS idx_notes_user_lesson ON lesson_notes(user_id, lesson_id, time_ms)");
            statement.executeUpdate("CREATE INDEX IF NOT EXISTS idx_attempts_user ON quiz_attempts(user_id, question_id)");
            statement.executeUpdate("CREATE INDEX IF NOT EXISTS idx_completion_user ON lesson_completion(user_id, lesson_id)");
            statement.executeUpdate("CREATE INDEX IF NOT EXISTS idx_watch_user ON watch_events(user_id, lesson_id)");
        }
    }

    private void migrateTable(String table, String createSql, String copySql) throws SQLException {
        if (hasColumn(table, "user_id")) return;
        try (var statement = connection.createStatement()) {
            statement.executeUpdate("DROP TABLE IF EXISTS " + table + "_new");
            statement.executeUpdate(createSql);
            statement.executeUpdate(copySql);
            statement.executeUpdate("DROP TABLE " + table);
            statement.executeUpdate("ALTER TABLE " + table + "_new RENAME TO " + table);
        }
    }

    private boolean hasColumn(String table, String column) throws SQLException {
        try (var statement = connection.prepareStatement("PRAGMA table_info(" + table + ")");
             var rows = statement.executeQuery()) {
            while (rows.next()) if (column.equalsIgnoreCase(rows.getString("name"))) return true;
        }
        return false;
    }

    private void migrateClassroomMemberRoles() throws SQLException {
        String schema;
        try (var statement = connection.prepareStatement("SELECT sql FROM sqlite_master WHERE type='table' AND name='classroom_members'")) {
            try (var rows = statement.executeQuery()) { schema = rows.next() ? rows.getString(1) : ""; }
        }
        if (schema != null && schema.toUpperCase().contains("ASSISTANT")) return;
        try (var statement = connection.createStatement()) {
            statement.executeUpdate("DROP TABLE IF EXISTS classroom_members_new");
            statement.executeUpdate("""
                CREATE TABLE classroom_members_new (
                    classroom_id TEXT NOT NULL,
                    user_id TEXT NOT NULL,
                    member_role TEXT NOT NULL CHECK (member_role IN ('OWNER', 'TEACHER', 'ASSISTANT', 'OBSERVER', 'STUDENT')),
                    joined_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP,
                    PRIMARY KEY (classroom_id, user_id),
                    FOREIGN KEY(classroom_id) REFERENCES classrooms(id) ON DELETE CASCADE,
                    FOREIGN KEY(user_id) REFERENCES auth_users(id) ON DELETE CASCADE
                )
                """);
            statement.executeUpdate("""
                INSERT INTO classroom_members_new (classroom_id, user_id, member_role, joined_at)
                SELECT cm.classroom_id, cm.user_id,
                    CASE WHEN cm.member_role='TEACHER' AND cm.user_id=c.owner_user_id THEN 'OWNER' ELSE cm.member_role END,
                    cm.joined_at
                FROM classroom_members cm JOIN classrooms c ON c.id=cm.classroom_id
                """);
            statement.executeUpdate("DROP TABLE classroom_members");
            statement.executeUpdate("ALTER TABLE classroom_members_new RENAME TO classroom_members");
        }
    }

    @Override public void close() throws SQLException { connection.close(); }
}
