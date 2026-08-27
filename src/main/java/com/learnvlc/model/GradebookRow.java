package com.learnvlc.model;

public record GradebookRow(String studentId, String username, int completed, int totalRequired,
                           int missing, Integer averageScore, String assignmentSummary) {
    @Override public String toString() {
        String average = averageScore == null ? "—" : averageScore + "%";
        return username + "  ·  " + completed + "/" + totalRequired + " complete  ·  "
                + missing + " missing  ·  average " + average + "  ·  " + assignmentSummary;
    }
}
