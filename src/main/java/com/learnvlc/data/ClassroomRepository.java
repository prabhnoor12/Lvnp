package com.learnvlc.data;

import com.learnvlc.model.Classroom;
import com.learnvlc.model.ClassroomAssignment;
import com.learnvlc.model.ClassroomStudent;
import com.learnvlc.model.AssignmentFeedback;
import com.learnvlc.model.GradebookRow;
import com.learnvlc.model.FeedbackHistory;
import com.learnvlc.model.ClassroomAnnouncement;
import com.learnvlc.model.ClassroomRole;
import com.learnvlc.model.ClassroomMember;

import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.security.SecureRandom;
import java.util.Optional;

/** Classroom, membership, and assignment persistence boundary. */
public final class ClassroomRepository {
    private static final String CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private final Database database;
    private final SecureRandom random = new SecureRandom();
    private final ActivityRepository activity;

    public ClassroomRepository(Database database) { this.database = database; this.activity = new ActivityRepository(database); }

    public void assertMember(String classroomId, String userId) throws SQLException {
        if (!hasMembership(classroomId, userId, null)) throw new SecurityException("User is not enrolled in this classroom.");
    }

    public void assertTeacher(String classroomId, String userId) throws SQLException {
        if (!hasInstructorMembership(classroomId, userId)) throw new SecurityException("User is not teaching in this classroom.");
    }

    public void assertOwner(String classroomId, String userId) throws SQLException {
        if (!hasMembership(classroomId, userId, "OWNER")) throw new SecurityException("Only the classroom owner can manage its teaching team.");
    }

    public Classroom createClassroom(String name, String courseId, String teacherId) throws SQLException {
        if (name == null || name.isBlank()) throw new IllegalArgumentException("Class name is required.");
        for (int attempt = 0; attempt < 5; attempt++) {
            String id = UUID.randomUUID().toString();
            String code = joinCode();
            try {
                database.connection().setAutoCommit(false);
                try (var classInsert = database.connection().prepareStatement(
                        "INSERT INTO classrooms (id, name, course_id, join_code, owner_user_id) VALUES (?, ?, ?, ?, ?)")) {
                    classInsert.setString(1, id); classInsert.setString(2, name.trim()); classInsert.setString(3, courseId);
                    classInsert.setString(4, code); classInsert.setString(5, teacherId); classInsert.executeUpdate();
                }
                try (var memberInsert = database.connection().prepareStatement(
                        "INSERT INTO classroom_members (classroom_id, user_id, member_role) VALUES (?, ?, 'OWNER')")) {
                    memberInsert.setString(1, id); memberInsert.setString(2, teacherId); memberInsert.executeUpdate();
                }
                database.connection().commit();
                return findById(id);
            } catch (SQLException e) {
                try { database.connection().rollback(); } catch (SQLException ignored) { }
                if (e.getMessage() == null || !e.getMessage().toLowerCase().contains("join_code")) throw e;
            } finally { database.connection().setAutoCommit(true); }
        }
        throw new SQLException("Could not generate a unique classroom join code.");
    }

    public Classroom joinByCode(String code, String userId) throws SQLException {
        Classroom classroom = findByCode(code);
        if (classroom == null) throw new IllegalArgumentException("No classroom was found for that join code.");
        try (var statement = database.connection().prepareStatement(
                "INSERT OR IGNORE INTO classroom_members (classroom_id, user_id, member_role) VALUES (?, ?, 'STUDENT')")) {
            statement.setString(1, classroom.id()); statement.setString(2, userId); statement.executeUpdate();
        }
        safeRecord("STUDENT_JOINED", classroom.id(), classroom.courseId(), userId, userId, "Student joined " + classroom.name());
        return classroom;
    }

    public List<Classroom> classroomsForUser(String userId) throws SQLException {
        List<Classroom> result = new ArrayList<>();
        String sql = """
            SELECT c.id, c.name, c.course_id, co.title, c.join_code, c.owner_user_id
            FROM classrooms c JOIN classroom_members cm ON cm.classroom_id=c.id
            JOIN courses co ON co.id=c.course_id WHERE cm.user_id=? ORDER BY c.name
            """;
        try (var statement = database.connection().prepareStatement(sql)) {
            statement.setString(1, userId);
            try (var rows = statement.executeQuery()) { while (rows.next()) result.add(classroom(rows)); }
        }
        return result;
    }

    public List<ClassroomAssignment> assignments(String classroomId) throws SQLException {
        List<ClassroomAssignment> result = new ArrayList<>();
        String sql = "SELECT id, classroom_id, title, course_id, due_at, required, created_by FROM classroom_assignments WHERE classroom_id=? ORDER BY due_at IS NULL, due_at, title";
        try (var statement = database.connection().prepareStatement(sql)) {
            statement.setString(1, classroomId);
            try (var rows = statement.executeQuery()) {
                while (rows.next()) result.add(new ClassroomAssignment(rows.getString(1), rows.getString(2), rows.getString(3), rows.getString(4),
                        parseInstant(rows.getString(5)), rows.getInt(6) != 0, rows.getString(7)));
            }
        }
        return result;
    }

    public ClassroomAssignment createAssignment(String classroomId, String title, String courseId,
                                                Instant dueAt, boolean required, String teacherId) throws SQLException {
        assertTeacher(classroomId, teacherId);
        if (title == null || title.isBlank()) throw new IllegalArgumentException("Assignment title is required.");
        String id = UUID.randomUUID().toString();
        String sql = "INSERT INTO classroom_assignments (id, classroom_id, title, course_id, due_at, required, created_by) VALUES (?, ?, ?, ?, ?, ?, ?)";
        try (var statement = database.connection().prepareStatement(sql)) {
            statement.setString(1, id); statement.setString(2, classroomId); statement.setString(3, title.trim()); statement.setString(4, courseId);
            if (dueAt == null) statement.setNull(5, java.sql.Types.VARCHAR); else statement.setString(5, dueAt.toString());
            statement.setInt(6, required ? 1 : 0); statement.setString(7, teacherId); statement.executeUpdate();
        }
        safeRecord("ASSIGNMENT_CREATED", classroomId, courseId, teacherId, null, "Assignment created: " + title.trim());
        return assignments(classroomId).stream().filter(item -> item.id().equals(id)).findFirst().orElseThrow();
    }

    public void markAssignmentComplete(String assignmentId, String userId) throws SQLException {
        assertStudentForAssignmentForService(assignmentId, userId);
        try (var statement = database.connection().prepareStatement(
                "INSERT OR IGNORE INTO classroom_assignment_progress (assignment_id, user_id) VALUES (?, ?)")) {
            statement.setString(1, assignmentId); statement.setString(2, userId); statement.executeUpdate();
        }
    }

    public java.util.Set<String> completedAssignments(String classroomId, String userId) throws SQLException {
        java.util.Set<String> result = new java.util.HashSet<>();
        String sql = "SELECT p.assignment_id FROM classroom_assignment_progress p JOIN classroom_assignments a ON a.id=p.assignment_id WHERE a.classroom_id=? AND p.user_id=?";
        try (var statement = database.connection().prepareStatement(sql)) {
            statement.setString(1, classroomId); statement.setString(2, userId);
            try (var rows = statement.executeQuery()) { while (rows.next()) result.add(rows.getString(1)); }
        }
        return result;
    }

    public int studentCount(String classroomId) throws SQLException {
        try (var statement = database.connection().prepareStatement("SELECT COUNT(*) FROM classroom_members WHERE classroom_id=? AND member_role='STUDENT'")) {
            statement.setString(1, classroomId);
            try (var rows = statement.executeQuery()) { return rows.next() ? rows.getInt(1) : 0; }
        }
    }

    public int completionPercent(String classroomId) throws SQLException {
        String workloadSql = """
            SELECT COALESCE(ROUND(100.0 * (SELECT COUNT(*) FROM classroom_assignment_progress p
                JOIN classroom_assignments a ON a.id=p.assignment_id WHERE a.classroom_id=? AND a.required=1)
                / NULLIF((SELECT COUNT(*) FROM classroom_members WHERE classroom_id=? AND member_role='STUDENT')
                    * (SELECT COUNT(*) FROM classroom_assignments WHERE classroom_id=? AND required=1), 0)), 0)
            """;
        try (var statement = database.connection().prepareStatement(workloadSql)) {
            statement.setString(1, classroomId); statement.setString(2, classroomId); statement.setString(3, classroomId);
            try (var rows = statement.executeQuery()) { return rows.next() ? rows.getInt(1) : 0; }
        }
    }

    public int assignmentCount(String classroomId) throws SQLException {
        try (var statement = database.connection().prepareStatement("SELECT COUNT(*) FROM classroom_assignments WHERE classroom_id=?")) {
            statement.setString(1, classroomId);
            try (var rows = statement.executeQuery()) { return rows.next() ? rows.getInt(1) : 0; }
        }
    }

    public Integer averageScore(String classroomId) throws SQLException {
        String sql = "SELECT ROUND(AVG(f.score)) FROM classroom_assignment_feedback f JOIN classroom_assignments a ON a.id=f.assignment_id WHERE a.classroom_id=? AND f.score IS NOT NULL";
        try (var statement = database.connection().prepareStatement(sql)) {
            statement.setString(1, classroomId);
            try (var rows = statement.executeQuery()) { return rows.next() && rows.getObject(1) != null ? rows.getInt(1) : null; }
        }
    }

    public List<ClassroomStudent> students(String classroomId) throws SQLException {
        // The service performs the RBAC check; this query is still limited by the selected class.
        List<ClassroomStudent> result = new ArrayList<>();
        String sql = "SELECT u.id, u.username FROM classroom_members cm JOIN auth_users u ON u.id=cm.user_id WHERE cm.classroom_id=? AND cm.member_role='STUDENT' ORDER BY u.username";
        try (var statement = database.connection().prepareStatement(sql)) {
            statement.setString(1, classroomId);
            try (var rows = statement.executeQuery()) { while (rows.next()) result.add(new ClassroomStudent(rows.getString(1), rows.getString(2))); }
        }
        return result;
    }

    public List<ClassroomMember> teamMembers(String classroomId) throws SQLException {
        List<ClassroomMember> result = new ArrayList<>();
        String sql = "SELECT u.id, u.username, cm.member_role FROM classroom_members cm JOIN auth_users u ON u.id=cm.user_id WHERE cm.classroom_id=? AND cm.member_role <> 'STUDENT' ORDER BY CASE cm.member_role WHEN 'OWNER' THEN 0 WHEN 'TEACHER' THEN 1 WHEN 'ASSISTANT' THEN 2 ELSE 3 END, u.username";
        try (var statement = database.connection().prepareStatement(sql)) {
            statement.setString(1, classroomId);
            try (var rows = statement.executeQuery()) {
                while (rows.next()) result.add(new ClassroomMember(rows.getString(1), rows.getString(2), ClassroomRole.valueOf(rows.getString(3))));
            }
        }
        return result;
    }

    public void addTeamMember(String classroomId, String username, ClassroomRole role, String ownerId) throws SQLException {
        assertOwner(classroomId, ownerId);
        if (role == null || role == ClassroomRole.OWNER || role == ClassroomRole.STUDENT)
            throw new IllegalArgumentException("Choose Teacher, Assistant, or Observer for a team member.");
        String userId;
        try (var statement = database.connection().prepareStatement("SELECT id FROM auth_users WHERE username=? COLLATE NOCASE")) {
            statement.setString(1, username == null ? "" : username.trim());
            try (var rows = statement.executeQuery()) { if (!rows.next()) throw new IllegalArgumentException("No user exists with that username."); userId = rows.getString(1); }
        }
        if (userId.equals(ownerId)) throw new IllegalArgumentException("The owner cannot be changed into another team role.");
        String sql = """
            INSERT INTO classroom_members (classroom_id, user_id, member_role) VALUES (?, ?, ?)
            ON CONFLICT(classroom_id, user_id) DO UPDATE SET member_role=excluded.member_role
            """;
        try (var statement = database.connection().prepareStatement(sql)) {
            statement.setString(1, classroomId); statement.setString(2, userId); statement.setString(3, role.name()); statement.executeUpdate();
        }
    }

    public void removeTeamMember(String classroomId, String memberId, String ownerId) throws SQLException {
        assertOwner(classroomId, ownerId);
        if (memberId.equals(ownerId)) throw new IllegalArgumentException("The classroom owner cannot be removed.");
        try (var statement = database.connection().prepareStatement(
                "DELETE FROM classroom_members WHERE classroom_id=? AND user_id=? AND member_role <> 'STUDENT'")) {
            statement.setString(1, classroomId); statement.setString(2, memberId);
            statement.executeUpdate();
        }
    }

    private boolean hasInstructorMembership(String classroomId, String userId) throws SQLException {
        String sql = "SELECT 1 FROM classroom_members WHERE classroom_id=? AND user_id=? AND member_role IN ('OWNER', 'TEACHER', 'ASSISTANT')";
        try (var statement = database.connection().prepareStatement(sql)) {
            statement.setString(1, classroomId); statement.setString(2, userId);
            try (var rows = statement.executeQuery()) { return rows.next(); }
        }
    }

    public void saveFeedback(String assignmentId, String studentId, Integer score, String feedback, String gradedBy) throws SQLException {
        String feedbackClassroomId;
        String membershipSql = """
            SELECT a.classroom_id FROM classroom_assignments a
            JOIN classroom_members teacher ON teacher.classroom_id=a.classroom_id
                AND teacher.user_id=? AND teacher.member_role IN ('OWNER', 'TEACHER', 'ASSISTANT')
            JOIN classroom_members student ON student.classroom_id=a.classroom_id
                AND student.user_id=? AND student.member_role='STUDENT'
            WHERE a.id=?
            """;
        try (var check = database.connection().prepareStatement(membershipSql)) {
            check.setString(1, gradedBy); check.setString(2, studentId); check.setString(3, assignmentId);
            try (var rows = check.executeQuery()) { if (!rows.next()) throw new SecurityException("Teacher and student must belong to the assignment classroom."); feedbackClassroomId = rows.getString(1); }
        }
        if (score != null && (score < 0 || score > 100)) throw new IllegalArgumentException("Score must be between 0 and 100.");
        Integer previousScore = null;
        String previousFeedback = "";
        try (var previous = database.connection().prepareStatement(
                "SELECT score, feedback FROM classroom_assignment_feedback WHERE assignment_id=? AND student_id=?")) {
            previous.setString(1, assignmentId); previous.setString(2, studentId);
            try (var rows = previous.executeQuery()) {
                if (rows.next()) { previousScore = (Integer) rows.getObject(1); previousFeedback = rows.getString(2); }
            }
        }
        String sql = """
            INSERT INTO classroom_assignment_feedback (assignment_id, student_id, score, feedback, graded_by)
            VALUES (?, ?, ?, ?, ?)
            ON CONFLICT(assignment_id, student_id) DO UPDATE SET score=excluded.score,
                feedback=excluded.feedback, graded_by=excluded.graded_by, graded_at=CURRENT_TIMESTAMP
            """;
        try (var statement = database.connection().prepareStatement(sql)) {
            statement.setString(1, assignmentId); statement.setString(2, studentId);
            if (score == null) statement.setNull(3, java.sql.Types.INTEGER); else statement.setInt(3, score);
            statement.setString(4, feedback == null ? "" : feedback.trim()); statement.setString(5, gradedBy); statement.executeUpdate();
        }
        try (var history = database.connection().prepareStatement("""
                INSERT INTO classroom_feedback_history (assignment_id, student_id, previous_score, new_score,
                    previous_feedback, new_feedback, changed_by)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """)) {
            history.setString(1, assignmentId); history.setString(2, studentId);
            if (previousScore == null) history.setNull(3, java.sql.Types.INTEGER); else history.setInt(3, previousScore);
            if (score == null) history.setNull(4, java.sql.Types.INTEGER); else history.setInt(4, score);
            history.setString(5, previousFeedback == null ? "" : previousFeedback);
            history.setString(6, feedback == null ? "" : feedback.trim()); history.setString(7, gradedBy);
            history.executeUpdate();
        }
        safeRecord("FEEDBACK_SUBMITTED", feedbackClassroomId, null, gradedBy, studentId, "Feedback submitted for assignment " + assignmentId);
    }

    public Optional<AssignmentFeedback> feedback(String assignmentId, String studentId) throws SQLException {
        String sql = "SELECT assignment_id, student_id, score, feedback, graded_by, graded_at FROM classroom_assignment_feedback WHERE assignment_id=? AND student_id=?";
        try (var statement = database.connection().prepareStatement(sql)) {
            statement.setString(1, assignmentId); statement.setString(2, studentId);
            try (var rows = statement.executeQuery()) {
                if (!rows.next()) return Optional.empty();
                return Optional.of(new AssignmentFeedback(rows.getString(1), rows.getString(2),
                        rows.getObject(3) == null ? null : rows.getInt(3), rows.getString(4), rows.getString(5), parseInstant(rows.getString(6))));
            }
        }
    }

    public List<FeedbackHistory> feedbackHistory(String assignmentId, String studentId) throws SQLException {
        List<FeedbackHistory> result = new ArrayList<>();
        String sql = "SELECT h.id, h.assignment_id, h.student_id, h.previous_score, h.new_score, h.previous_feedback, h.new_feedback, u.username, h.changed_at "
                + "FROM classroom_feedback_history h JOIN auth_users u ON u.id=h.changed_by WHERE h.assignment_id=? AND h.student_id=? ORDER BY h.changed_at DESC, h.id DESC";
        try (var statement = database.connection().prepareStatement(sql)) {
            statement.setString(1, assignmentId); statement.setString(2, studentId);
            try (var rows = statement.executeQuery()) {
                while (rows.next()) result.add(new FeedbackHistory(rows.getLong(1), rows.getString(2), rows.getString(3),
                        (Integer) rows.getObject(4), (Integer) rows.getObject(5), rows.getString(6), rows.getString(7),
                        rows.getString(8), parseInstant(rows.getString(9))));
            }
        }
        return result;
    }

    public List<GradebookRow> gradebook(String classroomId) throws SQLException {
        record Working(String id, String username, int completed, int total, int scoreSum, int scored, StringBuilder summary) { }
        java.util.Map<String, Working> rowsByStudent = new java.util.LinkedHashMap<>();
        for (ClassroomStudent student : students(classroomId)) {
            rowsByStudent.put(student.userId(), new Working(student.userId(), student.username(), 0, 0, 0, 0, new StringBuilder()));
        }
        String sql = """
            SELECT u.id, u.username, a.id, a.title, a.required,
                   p.assignment_id, f.score
            FROM classroom_members cm JOIN auth_users u ON u.id=cm.user_id
            CROSS JOIN classroom_assignments a
            LEFT JOIN classroom_assignment_progress p ON p.assignment_id=a.id AND p.user_id=u.id
            LEFT JOIN classroom_assignment_feedback f ON f.assignment_id=a.id AND f.student_id=u.id
            WHERE cm.classroom_id=? AND cm.member_role='STUDENT' AND a.classroom_id=?
            ORDER BY u.username, a.title
            """;
        try (var statement = database.connection().prepareStatement(sql)) {
            statement.setString(1, classroomId); statement.setString(2, classroomId);
            try (var result = statement.executeQuery()) {
                while (result.next()) {
                    String studentId = result.getString(1);
                    Working current = rowsByStudent.get(studentId);
                    if (current == null) {
                        current = new Working(studentId, result.getString(2), 0, 0, 0, 0, new StringBuilder());
                        rowsByStudent.put(studentId, current);
                    }
                    if (result.getInt(5) != 0) {
                        int completed = current.completed() + (result.getString(6) == null ? 0 : 1);
                        int scoreSum = current.scoreSum(); int scored = current.scored();
                        Integer score = result.getObject(7) == null ? null : result.getInt(7);
                        if (score != null) { scoreSum += score; scored++; }
                        StringBuilder summary = current.summary();
                        if (summary.length() > 0) summary.append("; ");
                        summary.append(result.getString(4)).append(": ").append(result.getString(6) == null ? "missing" : "complete");
                        current = new Working(current.id(), current.username(), completed, current.total() + 1, scoreSum, scored, summary);
                        rowsByStudent.put(studentId, current);
                    }
                }
            }
        }
        List<GradebookRow> result = new ArrayList<>();
        for (Working row : rowsByStudent.values()) {
            GradebookRow gradebookRow = new GradebookRow(row.id(), row.username(), row.completed(), row.total(), row.total() - row.completed(),
                    row.scored() == 0 ? null : Math.round((float) row.scoreSum() / row.scored()), row.summary().toString());
            result.add(gradebookRow);
            if (gradebookRow.missing() > 0) recordFallingBehind(classroomId, gradebookRow);
        }
        return result;
    }

    public List<ClassroomAnnouncement> announcements(String classroomId) throws SQLException {
        List<ClassroomAnnouncement> result = new ArrayList<>();
        String sql = "SELECT id, classroom_id, title, body, created_by, created_at FROM classroom_announcements WHERE classroom_id=? ORDER BY created_at DESC";
        try (var statement = database.connection().prepareStatement(sql)) {
            statement.setString(1, classroomId);
            try (var rows = statement.executeQuery()) {
                while (rows.next()) result.add(new ClassroomAnnouncement(rows.getString(1), rows.getString(2), rows.getString(3),
                        rows.getString(4), rows.getString(5), parseInstant(rows.getString(6))));
            }
        }
        return result;
    }

    public ClassroomAnnouncement createAnnouncement(String classroomId, String title, String body, String createdBy) throws SQLException {
        assertTeacher(classroomId, createdBy);
        if (title == null || title.isBlank()) throw new IllegalArgumentException("Announcement title is required.");
        if (body == null || body.isBlank()) throw new IllegalArgumentException("Announcement message is required.");
        String id = UUID.randomUUID().toString();
        try (var statement = database.connection().prepareStatement(
                "INSERT INTO classroom_announcements (id, classroom_id, title, body, created_by) VALUES (?, ?, ?, ?, ?)")) {
            statement.setString(1, id); statement.setString(2, classroomId); statement.setString(3, title.trim());
            statement.setString(4, body.trim()); statement.setString(5, createdBy); statement.executeUpdate();
        }
        safeRecord("ANNOUNCEMENT_POSTED", classroomId, null, createdBy, null, "Announcement posted: " + title.trim());
        return announcements(classroomId).stream().filter(item -> item.id().equals(id)).findFirst().orElseThrow();
    }

    private Classroom findById(String id) throws SQLException {
        try (var statement = database.connection().prepareStatement("SELECT c.id, c.name, c.course_id, co.title, c.join_code, c.owner_user_id FROM classrooms c JOIN courses co ON co.id=c.course_id WHERE c.id=?")) {
            statement.setString(1, id);
            try (var rows = statement.executeQuery()) { return rows.next() ? classroom(rows) : null; }
        }
    }

    private Classroom findByCode(String code) throws SQLException {
        try (var statement = database.connection().prepareStatement("SELECT c.id, c.name, c.course_id, co.title, c.join_code, c.owner_user_id FROM classrooms c JOIN courses co ON co.id=c.course_id WHERE c.join_code=? COLLATE NOCASE")) {
            statement.setString(1, code == null ? "" : code.trim());
            try (var rows = statement.executeQuery()) { return rows.next() ? classroom(rows) : null; }
        }
    }

    private static Classroom classroom(java.sql.ResultSet rows) throws SQLException {
        return new Classroom(rows.getString(1), rows.getString(2), rows.getString(3), rows.getString(4), rows.getString(5), rows.getString(6));
    }

    public void assertStudentForAssignmentForService(String assignmentId, String userId) throws SQLException {
        String sql = "SELECT 1 FROM classroom_assignments a JOIN classroom_members cm ON cm.classroom_id=a.classroom_id WHERE a.id=? AND cm.user_id=? AND cm.member_role='STUDENT'";
        try (var statement = database.connection().prepareStatement(sql)) {
            statement.setString(1, assignmentId); statement.setString(2, userId);
            try (var rows = statement.executeQuery()) { if (!rows.next()) throw new SecurityException("Student is not enrolled in this assignment's classroom."); }
        }
    }

    private boolean hasMembership(String classroomId, String userId, String role) throws SQLException {
        String sql = "SELECT 1 FROM classroom_members WHERE classroom_id=? AND user_id=?" + (role == null ? "" : " AND member_role=?");
        try (var statement = database.connection().prepareStatement(sql)) {
            statement.setString(1, classroomId); statement.setString(2, userId);
            if (role != null) statement.setString(3, role);
            try (var rows = statement.executeQuery()) { return rows.next(); }
        }
    }

    private String joinCode() {
        StringBuilder code = new StringBuilder(6);
        for (int i = 0; i < 6; i++) code.append(CODE_ALPHABET.charAt(random.nextInt(CODE_ALPHABET.length())));
        return code.toString();
    }

    private static Instant parseInstant(String value) {
        if (value == null || value.isBlank()) return null;
        try { return Instant.parse(value); }
        catch (DateTimeParseException ignored) {
            return LocalDateTime.parse(value.replace(' ', 'T')).toInstant(ZoneOffset.UTC);
        }
    }

    private void safeRecord(String type, String classroomId, String courseId, String actorId, String targetId, String details) {
        try { activity.record(type, classroomId, courseId, actorId, targetId, details); }
        catch (SQLException ignored) { /* Activity feed failure must not roll back classroom work. */ }
    }

    private void recordFallingBehind(String classroomId, GradebookRow row) {
        try (var check = database.connection().prepareStatement("SELECT 1 FROM activity_events WHERE event_type='STUDENT_FALLING_BEHIND' AND classroom_id=? AND target_user_id=? AND created_at >= datetime('now', '-1 day') LIMIT 1")) {
            check.setString(1, classroomId); check.setString(2, row.studentId());
            try (var rows = check.executeQuery()) { if (rows.next()) return; }
        } catch (SQLException ignored) { return; }
        safeRecord("STUDENT_FALLING_BEHIND", classroomId, null, null, row.studentId(), row.username() + " has " + row.missing() + " missing required assignment(s)");
    }
}
