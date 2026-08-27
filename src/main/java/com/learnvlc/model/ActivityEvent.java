package com.learnvlc.model;

import java.time.Instant;

public record ActivityEvent(long id, String eventType, String classroomId, String courseId,
                            String actorUsername, String targetUsername, String details, Instant createdAt) {
    @Override public String toString() {
        String actor = actorUsername == null ? "System" : actorUsername;
        return createdAt + "  ·  " + actor + "  ·  " + eventType + "  ·  " + details;
    }
}
