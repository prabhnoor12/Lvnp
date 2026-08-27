package com.learnvlc.model;

import java.time.Instant;

public record AssignmentFeedback(String assignmentId, String studentId, Integer score, String feedback,
                                 String gradedBy, Instant gradedAt) { }
