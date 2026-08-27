package com.learnvlc.model;

/** Safe, read-only summary shown before a course manifest is imported. */
public record CourseImportPreview(String title, int moduleCount, int lessonCount,
                                 int transcriptCount, int questionCount) { }
