package com.learnvlc.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LessonProgressTest {
    @Test void percentIsClampedAndHandlesUnknownDuration() {
        assertEquals(0, new LessonProgress("l", "v", 10, 0).percent());
        assertEquals(50, new LessonProgress("l", "v", 5, 10).percent());
        assertEquals(100, new LessonProgress("l", "v", 20, 10).percent());
    }
}
