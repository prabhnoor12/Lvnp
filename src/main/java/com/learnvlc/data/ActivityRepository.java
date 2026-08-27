package com.learnvlc.data;

import com.learnvlc.model.ActivityEvent;

import java.sql.SQLException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** Durable team activity feed with access filtering at query time. */
public final class ActivityRepository {
    private final Database database;

    public ActivityRepository(Database database) { this.database = database; }

    public void record(String type, String classroomId, String courseId, String actorId, String targetId, String details) throws SQLException {
        try (var statement = database.connection().prepareStatement("INSERT INTO activity_events (event_type, classroom_id, course_id, actor_user_id, target_user_id, details) VALUES (?, ?, ?, ?, ?, ?)")) {
            statement.setString(1, type); statement.setString(2, classroomId); statement.setString(3, courseId); statement.setString(4, actorId); statement.setString(5, targetId); statement.setString(6, details == null ? "" : details); statement.executeUpdate();
        }
    }

    public List<ActivityEvent> events(String userId, boolean admin, boolean teamMember, String classroomId, String person, String eventType) throws SQLException {
        List<ActivityEvent> result = new ArrayList<>();
        StringBuilder sql = new StringBuilder("""
            SELECT e.id, e.event_type, e.classroom_id, e.course_id, actor.username, target.username, e.details, e.created_at
            FROM activity_events e LEFT JOIN auth_users actor ON actor.id=e.actor_user_id
            LEFT JOIN auth_users target ON target.id=e.target_user_id
            WHERE (e.actor_user_id=? OR e.target_user_id=? OR e.classroom_id IN (SELECT classroom_id FROM classroom_members WHERE user_id=?)
                   OR e.course_id IN (SELECT id FROM courses WHERE owner_user_id=?) OR (?=1 AND e.course_id IS NOT NULL))
            """);
        if (admin) sql = new StringBuilder("SELECT e.id, e.event_type, e.classroom_id, e.course_id, actor.username, target.username, e.details, e.created_at FROM activity_events e LEFT JOIN auth_users actor ON actor.id=e.actor_user_id LEFT JOIN auth_users target ON target.id=e.target_user_id WHERE 1=1 ");
        if (classroomId != null && !classroomId.isBlank()) sql.append(" AND e.classroom_id=?");
        if (person != null && !person.isBlank()) sql.append(" AND (LOWER(actor.username) LIKE LOWER(?) OR LOWER(target.username) LIKE LOWER(?))");
        if (eventType != null && !eventType.isBlank()) sql.append(" AND e.event_type=?");
        sql.append(" ORDER BY e.created_at DESC, e.id DESC LIMIT 250");
        try (var statement = database.connection().prepareStatement(sql.toString())) {
            int index = 1;
            if (!admin) { statement.setString(index++, userId); statement.setString(index++, userId); statement.setString(index++, userId); statement.setString(index++, userId); statement.setInt(index++, teamMember ? 1 : 0); }
            if (classroomId != null && !classroomId.isBlank()) statement.setString(index++, classroomId);
            if (person != null && !person.isBlank()) { String query = "%" + person.trim() + "%"; statement.setString(index++, query); statement.setString(index++, query); }
            if (eventType != null && !eventType.isBlank()) statement.setString(index, eventType);
            try (var rows = statement.executeQuery()) {
                while (rows.next()) result.add(new ActivityEvent(rows.getLong(1), rows.getString(2), rows.getString(3), rows.getString(4), rows.getString(5), rows.getString(6), rows.getString(7), parseInstant(rows.getString(8))));
            }
        }
        return result;
    }

    private static Instant parseInstant(String value) {
        if (value == null || value.isBlank()) return null;
        try { return Instant.parse(value); } catch (Exception ignored) { return java.time.LocalDateTime.parse(value.replace(' ', 'T')).toInstant(java.time.ZoneOffset.UTC); }
    }
}
