package com.learnvlc.model;

public record Lesson(String id, String moduleId, String title, String videoPath, int sortOrder) {
    @Override public String toString() { return title; }
}
