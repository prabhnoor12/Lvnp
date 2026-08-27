package com.learnvlc.model;

import java.time.Instant;

public record ClassroomAssignment(String id, String classroomId, String title, String courseId,
                                  Instant dueAt, boolean required, String createdBy) {
    @Override public String toString() {
        return title + (required ? "  · required" : "  · optional");
    }
}
