package com.learnvlc.model;

/** A learner's practical response and optional teacher feedback. */
public record PracticeSubmission(String userId, String lessonId, String response, String feedback, Integer score) { }
