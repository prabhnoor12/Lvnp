package com.learnvlc.model;

public record ClassroomMember(String userId, String username, ClassroomRole role) {
    @Override public String toString() { return username + "  ·  " + role.name().toLowerCase(); }
}
