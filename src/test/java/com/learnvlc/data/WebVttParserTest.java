package com.learnvlc.data;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class WebVttParserTest {
    @Test void parsesCueIdsMultilineTextAndHourTimestamps() {
        var cues = WebVttParser.parse(List.of(
                "WEBVTT", "", "intro", "00:00:01.500 --> 00:00:03.000", "Welcome to the lesson.", "",
                "00:01:02.000 --> 01:02:03.250", "Second line", "continues here", ""));
        assertEquals(2, cues.size());
        assertEquals(1500, cues.getFirst().startMs());
        assertEquals("Second line continues here", cues.getLast().text());
        assertEquals(3_723_250, cues.getLast().endMs());
    }
}
