package com.learnvlc.data;

import com.learnvlc.model.CourseStatus;
import com.learnvlc.model.CourseVersion;
import com.learnvlc.model.WorkspaceCourse;

import java.sql.SQLException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Shared course metadata, lifecycle, tags, ownership, and version history. */
public final class CourseWorkspaceRepository {
    private final Database database;
    private final ActivityRepository activity;

    public CourseWorkspaceRepository(Database database) {
        this.database = database;
        this.activity = new ActivityRepository(database);
    }

    public List<WorkspaceCourse> courses(String search, String folderId, String tag) throws SQLException {
        List<WorkspaceCourse> result = new ArrayList<>();
        StringBuilder sql = new StringBuilder("""
            SELECT c.id, c.title, c.description, c.status, c.folder_id, f.name,
                   u.username, c.version, COALESCE(GROUP_CONCAT(DISTINCT t.tag), '')
            FROM courses c LEFT JOIN course_folders f ON f.id=c.folder_id
            LEFT JOIN auth_users u ON u.id=c.owner_user_id
            LEFT JOIN course_tags t ON t.course_id=c.id
            WHERE (LOWER(c.title) LIKE ? OR LOWER(c.description) LIKE ?)
            """);
        if (folderId != null && !folderId.isBlank()) sql.append(" AND c.folder_id=?");
        if (tag != null && !tag.isBlank()) sql.append(" AND EXISTS (SELECT 1 FROM course_tags tf WHERE tf.course_id=c.id AND LOWER(tf.tag)=LOWER(?))");
        sql.append(" GROUP BY c.id ORDER BY c.title");
        try (var statement = database.connection().prepareStatement(sql.toString())) {
            String query = "%" + (search == null ? "" : search.trim().toLowerCase()) + "%";
            int index = 1; statement.setString(index++, query); statement.setString(index++, query);
            if (folderId != null && !folderId.isBlank()) statement.setString(index++, folderId);
            if (tag != null && !tag.isBlank()) statement.setString(index, tag.trim());
            try (var rows = statement.executeQuery()) {
                while (rows.next()) result.add(new WorkspaceCourse(rows.getString(1), rows.getString(2), rows.getString(3),
                        CourseStatus.valueOf(rows.getString(4)), rows.getString(5), rows.getString(6), rows.getString(7), rows.getInt(8), rows.getString(9)));
            }
        }
        return result;
    }

    public List<String[]> folders() throws SQLException {
        List<String[]> result = new ArrayList<>();
        try (var statement = database.connection().prepareStatement("SELECT id, name FROM course_folders ORDER BY name");
             var rows = statement.executeQuery()) { while (rows.next()) result.add(new String[]{rows.getString(1), rows.getString(2)}); }
        return result;
    }

    public String createFolder(String name, String ownerUserId) throws SQLException {
        if (name == null || name.isBlank()) throw new IllegalArgumentException("Folder name is required.");
        String id = UUID.randomUUID().toString();
        try (var statement = database.connection().prepareStatement("INSERT INTO course_folders (id, name, owner_user_id) VALUES (?, ?, ?)")) {
            statement.setString(1, id); statement.setString(2, name.trim()); statement.setString(3, ownerUserId); statement.executeUpdate();
        }
        safeRecord("COURSE_FOLDER_CREATED", null, null, ownerUserId, null, name.trim());
        return id;
    }

    public void setFolder(String courseId, String folderId, String userId) throws SQLException {
        snapshotCurrent(courseId, userId);
        updateCourse("folder_id", folderId, courseId, userId);
        safeRecord("COURSE_UPDATED", null, courseId, userId, null, "Folder changed");
    }

    public void setStatus(String courseId, CourseStatus status, String userId) throws SQLException {
        snapshotCurrent(courseId, userId);
        updateCourse("status", status.name(), courseId, userId);
        safeRecord("COURSE_STATUS_CHANGED", null, courseId, userId, null, "Status changed to " + status);
    }

    public void updateMetadata(String courseId, String title, String description, String userId) throws SQLException {
        if (title == null || title.isBlank()) throw new IllegalArgumentException("Course title is required.");
        snapshotCurrent(courseId, userId);
        try (var statement = database.connection().prepareStatement(
                "UPDATE courses SET title=?, description=?, version=version+1, updated_by=?, updated_at=CURRENT_TIMESTAMP WHERE id=?")) {
            statement.setString(1, title.trim()); statement.setString(2, description == null ? "" : description.trim());
            statement.setString(3, userId); statement.setString(4, courseId); statement.executeUpdate();
        }
        safeRecord("COURSE_METADATA_UPDATED", null, courseId, userId, null, "Course title or description updated");
    }

    public void claimOwnership(String courseId, String userId) throws SQLException {
        try (var statement = database.connection().prepareStatement("UPDATE courses SET owner_user_id=?, updated_by=?, updated_at=CURRENT_TIMESTAMP WHERE id=? AND (owner_user_id IS NULL OR owner_user_id=?)")) {
            statement.setString(1, userId); statement.setString(2, userId); statement.setString(3, courseId); statement.setString(4, userId);
            if (statement.executeUpdate() == 0) throw new IllegalStateException("This course already has another owner.");
        }
        safeRecord("COURSE_OWNERSHIP_CHANGED", null, courseId, userId, null, "Course ownership claimed");
    }

    public void addTag(String courseId, String tag, String userId) throws SQLException {
        if (tag == null || tag.isBlank()) throw new IllegalArgumentException("Tag is required.");
        if (tag.contains(",")) throw new IllegalArgumentException("Tags cannot contain commas.");
        tag = tag.trim();
        try (var statement = database.connection().prepareStatement("INSERT OR IGNORE INTO course_tags (course_id, tag) VALUES (?, ?)")) {
            statement.setString(1, courseId); statement.setString(2, tag); statement.executeUpdate();
        }
        safeRecord("COURSE_TAGGED", null, courseId, userId, null, "Tag added: " + tag);
    }

    public List<CourseVersion> versions(String courseId) throws SQLException {
        List<CourseVersion> result = new ArrayList<>();
        String sql = "SELECT v.id, v.course_id, v.version_number, v.title, v.description, v.status, v.folder_id, v.tags, u.username, v.changed_at FROM course_versions v LEFT JOIN auth_users u ON u.id=v.changed_by WHERE v.course_id=? ORDER BY v.version_number DESC";
        try (var statement = database.connection().prepareStatement(sql)) {
            statement.setString(1, courseId);
            try (var rows = statement.executeQuery()) { while (rows.next()) result.add(new CourseVersion(rows.getString(1), rows.getString(2), rows.getInt(3), rows.getString(4), rows.getString(5), CourseStatus.valueOf(rows.getString(6)), rows.getString(7), rows.getString(8), rows.getString(9), parseInstant(rows.getString(10)))); }
        }
        return result;
    }

    public void rollback(String versionId, String userId) throws SQLException {
        CourseVersion version;
        try (var statement = database.connection().prepareStatement("SELECT id, course_id, version_number, title, description, status, folder_id, tags, changed_by, changed_at FROM course_versions WHERE id=?")) {
            statement.setString(1, versionId);
            try (var rows = statement.executeQuery()) {
                if (!rows.next()) throw new IllegalArgumentException("Version not found.");
                version = new CourseVersion(rows.getString(1), rows.getString(2), rows.getInt(3), rows.getString(4), rows.getString(5), CourseStatus.valueOf(rows.getString(6)), rows.getString(7), rows.getString(8), rows.getString(9), parseInstant(rows.getString(10)));
            }
        }
        database.connection().setAutoCommit(false);
        try {
            snapshotCurrent(version.courseId(), userId);
            try (var statement = database.connection().prepareStatement("UPDATE courses SET title=?, description=?, status=?, folder_id=?, version=version+1, updated_by=?, updated_at=CURRENT_TIMESTAMP WHERE id=?")) {
                statement.setString(1, version.title()); statement.setString(2, version.description()); statement.setString(3, version.status().name()); statement.setString(4, version.folderId()); statement.setString(5, userId); statement.setString(6, version.courseId()); statement.executeUpdate();
            }
            try (var delete = database.connection().prepareStatement("DELETE FROM course_tags WHERE course_id=?")) { delete.setString(1, version.courseId()); delete.executeUpdate(); }
            if (!version.tags().isBlank()) {
                try (var insert = database.connection().prepareStatement("INSERT OR IGNORE INTO course_tags (course_id, tag) VALUES (?, ?)")) {
                    for (String tag : version.tags().split(",")) { insert.setString(1, version.courseId()); insert.setString(2, tag.trim()); insert.addBatch(); }
                    insert.executeBatch();
                }
            }
            database.connection().commit();
        } catch (SQLException e) {
            database.connection().rollback(); throw e;
        } finally { database.connection().setAutoCommit(true); }
        safeRecord("COURSE_ROLLED_BACK", null, version.courseId(), userId, null, "Rolled back to version " + version.versionNumber());
    }

    private void snapshotCurrent(String courseId, String changedBy) throws SQLException {
        String sql = """
            INSERT OR IGNORE INTO course_versions (id, course_id, version_number, title, description, status, folder_id, tags, changed_by)
            SELECT ?, c.id, c.version, c.title, c.description, c.status, c.folder_id,
                   COALESCE((SELECT GROUP_CONCAT(tag, ',') FROM course_tags WHERE course_id=c.id), ''), ? FROM courses c WHERE c.id=?
            """;
        try (var statement = database.connection().prepareStatement(sql)) {
            statement.setString(1, UUID.randomUUID().toString()); statement.setString(2, changedBy); statement.setString(3, courseId); statement.executeUpdate();
        }
    }

    private void updateCourse(String column, String value, String courseId, String userId) throws SQLException {
        if (!column.equals("status") && !column.equals("folder_id")) throw new IllegalArgumentException("Unsupported course update.");
        String sql = "UPDATE courses SET " + column + "=?, version=version+1, updated_by=?, updated_at=CURRENT_TIMESTAMP WHERE id=?";
        try (var statement = database.connection().prepareStatement(sql)) { statement.setString(1, value); statement.setString(2, userId); statement.setString(3, courseId); statement.executeUpdate(); }
    }

    private static Instant parseInstant(String value) {
        if (value == null || value.isBlank()) return null;
        try { return Instant.parse(value); } catch (Exception ignored) { return java.time.LocalDateTime.parse(value.replace(' ', 'T')).toInstant(java.time.ZoneOffset.UTC); }
    }

    private void safeRecord(String type, String classroomId, String courseId, String actorId, String targetId, String details) {
        try { activity.record(type, classroomId, courseId, actorId, targetId, details); }
        catch (SQLException ignored) { }
    }
}
