package com.learnvlc.model;

import java.time.Instant;

/** Immutable audit entry for a classroom grade or feedback change. */
public record FeedbackHistory(long id, String assignmentId, String studentId,
                              Integer previousScore, Integer newScore,
                              String previousFeedback, String newFeedback,
                              String changedBy, Instant changedAt) {
    @Override public String toString() {
        String before = previousScore == null ? "—" : previousScore + "%";
        String after = newScore == null ? "—" : newScore + "%";
        return changedAt + " · " + before + " → " + after + " · by " + changedBy;
    }
}
