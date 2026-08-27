package com.learnvlc.data;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SubRipParserTest {
    @Test void parsesCueNumbersCommaMillisecondsAndMultilineText() {
        var cues = SubRipParser.parse(List.of(
                "1", "00:00:01,250 --> 00:00:03,500", "First line", "second line", "",
                "2", "00:01:02,000 --> 00:01:04,000", "Next cue", ""));
        assertEquals(2, cues.size());
        assertEquals(1250, cues.getFirst().startMs());
        assertEquals("First line second line", cues.getFirst().text());
    }
}
