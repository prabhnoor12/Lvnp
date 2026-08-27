package com.learnvlc.model;

/** A saved playback position for one lesson. */
public record LessonProgress(String lessonId, String videoPath, long positionMs, long durationMs) {
    public int percent() {
        return durationMs <= 0 ? 0 : (int) Math.min(100, Math.round(positionMs * 100.0 / durationMs));
    }
}
