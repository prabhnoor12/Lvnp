package com.learnvlc.model;

/** A chronological learning event shown in the study timeline. */
public record StudyEvent(long timeMs, String type, String text) { }
