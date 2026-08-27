package com.learnvlc.model;

import java.time.Instant;

public record CourseVersion(String id, String courseId, int versionNumber, String title, String description,
                            CourseStatus status, String folderId, String tags, String changedBy, Instant changedAt) {
    @Override public String toString() { return "v" + versionNumber + "  ·  " + status + "  ·  " + changedAt; }
}
