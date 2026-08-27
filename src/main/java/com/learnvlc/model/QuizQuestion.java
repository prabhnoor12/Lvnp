package com.learnvlc.model;

import java.util.List;

/** A multiple-choice knowledge-check question. */
public record QuizQuestion(long id, String lessonId, long timeMs, String prompt, List<String> options, int correctOption) { }
