package com.learnvlc.model;

public record WorkspaceCourse(String id, String title, String description, CourseStatus status,
                              String folderId, String folderName, String ownerUsername, int version, String tags) {
    @Override public String toString() {
        return title + "  ·  " + status + "  ·  v" + version + (tags.isBlank() ? "" : "  ·  " + tags);
    }
}
