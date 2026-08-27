package com.learnvlc.model;

public record Course(String id, String title, String description) {
    @Override public String toString() { return title; }
}
