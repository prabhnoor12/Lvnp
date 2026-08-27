package com.learnvlc.model;

/** A named point in a lesson video. */
public record Bookmark(long id, String lessonId, long timeMs, String label) { }
