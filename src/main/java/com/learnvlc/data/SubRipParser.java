package com.learnvlc.data;

import com.learnvlc.model.TranscriptCue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Parses the SubRip (.srt) subtitle format into transcript cues. */
public final class SubRipParser {
    private static final Pattern TIMING = Pattern.compile(
            "^\\s*(\\d{1,2}:\\d{2}:\\d{2}[,.]\\d{3})\\s*-->\\s*(\\d{1,2}:\\d{2}:\\d{2}[,.]\\d{3}).*$" );

    private SubRipParser() { }

    public static List<TranscriptCue> parse(Path file) throws IOException { return parse(Files.readAllLines(file)); }

    public static List<TranscriptCue> parse(List<String> lines) {
        List<TranscriptCue> cues = new ArrayList<>();
        int index = 0;
        while (index < lines.size()) {
            String line = lines.get(index).trim();
            Matcher timing = TIMING.matcher(line);
            if (!timing.matches() && index + 1 < lines.size()) timing = TIMING.matcher(lines.get(++index).trim());
            if (!timing.matches()) { index++; continue; }

            long start = WebVttParser.parseTime(timing.group(1).replace(',', '.'));
            long end = WebVttParser.parseTime(timing.group(2).replace(',', '.'));
            StringBuilder text = new StringBuilder();
            for (index++; index < lines.size() && !lines.get(index).trim().isEmpty(); index++) {
                if (text.length() > 0) text.append(' ');
                text.append(lines.get(index).trim());
            }
            if (end > start && text.length() > 0) cues.add(new TranscriptCue(start, end, text.toString()));
        }
        cues.sort(Comparator.comparingLong(TranscriptCue::startMs));
        return cues;
    }
}
