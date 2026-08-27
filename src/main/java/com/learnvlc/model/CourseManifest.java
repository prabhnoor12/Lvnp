package com.learnvlc.model;

import java.util.List;

/** Portable course.json structure used for validated course imports. */
public record CourseManifest(String title, String description, List<ModuleManifest> modules) {
    public record ModuleManifest(String title, List<LessonManifest> lessons) { }
    public record LessonManifest(String title, String video, String transcript, List<QuestionManifest> questions) { }
    public record QuestionManifest(long timeMs, String prompt, List<String> options, int correctOption) { }
}
