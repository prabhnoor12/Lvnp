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

/** Parses the WebVTT text format into ordered transcript cues. */
public final class WebVttParser {
    private static final Pattern TIMING = Pattern.compile(
            "^\\s*(\\d{1,2}:\\d{2}(?::\\d{2})?\\.\\d{3})\\s*-->\\s*(\\d{1,2}:\\d{2}(?::\\d{2})?\\.\\d{3})(?:\\s+.*)?$");

    private WebVttParser() { }

    public static List<TranscriptCue> parse(Path file) throws IOException { return parse(Files.readAllLines(file)); }

    public static List<TranscriptCue> parse(List<String> lines) {
        List<TranscriptCue> cues = new ArrayList<>();
        int index = 0;
        while (index < lines.size()) {
            String line = lines.get(index).trim();
            if (line.isEmpty() || line.equals("WEBVTT") || line.startsWith("NOTE") || line.startsWith("STYLE") || line.startsWith("REGION")) {
                index++;
                continue;
            }
            Matcher timing = TIMING.matcher(line);
            if (!timing.matches() && index + 1 < lines.size()) timing = TIMING.matcher(lines.get(++index).trim());
            if (!timing.matches()) { index++; continue; }

            long start = parseTime(timing.group(1));
            long end = parseTime(timing.group(2));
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

    static long parseTime(String value) {
        String[] parts = value.split(":");
        long hours = parts.length == 3 ? Long.parseLong(parts[0]) : 0;
        String minutesPart = parts.length == 3 ? parts[1] : parts[0];
        String secondsPart = parts.length == 3 ? parts[2] : parts[1];
        return Math.round((hours * 3600 + Long.parseLong(minutesPart) * 60 + Double.parseDouble(secondsPart)) * 1000);
    }
}
