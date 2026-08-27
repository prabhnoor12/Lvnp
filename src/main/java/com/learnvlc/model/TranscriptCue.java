package com.learnvlc.model;

/** A searchable, time-coded transcript entry. */
public record TranscriptCue(long startMs, long endMs, String text) {
    public boolean contains(long timeMs) { return timeMs >= startMs && timeMs < endMs; }
}
