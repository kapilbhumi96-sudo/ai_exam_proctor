package com.proctor.eval;

import com.proctor.rules.EventType;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.Reader;
import java.io.StringReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Reads the labels of a recorded clip: what really happened, and when.
 *
 * One event per line: TYPE,start_seconds,end_seconds. Blank lines and lines starting with # are ignored.
 *
 *     # type,start,end
 *     LOOKING_AWAY,12.0,18.5
 *     NO_FACE,40,47
 */
public final class LabelFile {

    private LabelFile() {
    }

    public static List<GroundTruthEvent> read(Path file) throws IOException {
        try (BufferedReader reader = Files.newBufferedReader(file)) {
            return parse(reader);
        }
    }

    public static List<GroundTruthEvent> parse(String text) {
        try {
            return parse(new StringReader(text));
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    public static List<GroundTruthEvent> parse(Reader source) throws IOException {
        BufferedReader reader = source instanceof BufferedReader br ? br : new BufferedReader(source);
        List<GroundTruthEvent> events = new ArrayList<>();
        int lineNumber = 0;
        String line;
        while ((line = reader.readLine()) != null) {
            lineNumber++;
            String trimmed = line.trim();
            if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                continue;
            }
            String[] parts = trimmed.split(",");
            if (parts.length != 3) {
                throw new IllegalArgumentException("line " + lineNumber + ": expected TYPE,start,end but found '" + trimmed + "'");
            }
            try {
                EventType type = EventType.valueOf(parts[0].trim().toUpperCase(Locale.ROOT).replace(' ', '_').replace('-', '_'));
                long start = Math.round(Double.parseDouble(parts[1].trim()) * 1000);
                long end = Math.round(Double.parseDouble(parts[2].trim()) * 1000);
                events.add(new GroundTruthEvent(type, start, end));
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException("line " + lineNumber + ": " + e.getMessage(), e);
            }
        }
        return events;
    }
}
