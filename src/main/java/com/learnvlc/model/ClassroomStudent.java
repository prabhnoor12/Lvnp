package com.learnvlc.model;

public record ClassroomStudent(String userId, String username) {
    @Override public String toString() { return username; }
}
