package com.learnvlc.model;

public record Module(String id, String courseId, String title, int sortOrder) {
    @Override public String toString() { return title; }
}
