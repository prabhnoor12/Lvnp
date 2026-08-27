package com.learnvlc.model;

/** A note attached to a point in a lesson video. */
public record LessonNote(long id, String lessonId, long timeMs, String text) { }
