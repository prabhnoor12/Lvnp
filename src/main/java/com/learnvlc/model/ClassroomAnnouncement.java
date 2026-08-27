package com.learnvlc.model;

import java.time.Instant;

public record ClassroomAnnouncement(String id, String classroomId, String title, String body,
                                    String createdBy, Instant createdAt) {
    @Override public String toString() { return title + "  ·  " + body; }
}
