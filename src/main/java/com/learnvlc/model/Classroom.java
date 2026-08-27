package com.learnvlc.model;

public record Classroom(String id, String name, String courseId, String courseTitle, String joinCode, String ownerUserId) {
    @Override public String toString() { return name + " — " + courseTitle; }
}
