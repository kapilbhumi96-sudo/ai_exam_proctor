package com.proctor.report;

import com.proctor.rules.EventType;
import com.proctor.storage.StoredEvent;
import com.proctor.util.TimeFormat;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Builds the text sent to the AI model. Only counts, times and peak angles are included: no video, no images,
 * and no candidate name unless the configuration allows it. Pure Java.
 */
public final class PromptBuilder {

    private PromptBuilder() {
    }

    /** The rules the model must follow. */
    public static String systemPrompt() {
        return """
                You write short review reports for a human exam invigilator, based ONLY on the data of one \
                automated proctoring session.
                Rules:
                1. Use only the facts you are given. Never invent events, times, reasons or behaviour.
                2. The automated system can be wrong. Lighting, glasses, camera position and ordinary behaviour \
                can trigger events. Never say or imply that the candidate cheated. Describe what was observed \
                and suggest what a human should check.
                3. Be neutral, precise and calm. No emotional language.
                4. Write plain text with exactly these sections, each starting with a line that begins with "## ": \
                Summary, Key observations, Risk assessment, Suggested review steps, Limitations.
                5. Use lines that begin with "- " for bullet points.
                6. Keep the whole report under 300 words.
                """;
    }

    public static String userPrompt(ReportInput input, ReportConfig config) {
        StringBuilder sb = new StringBuilder();
        String who = config.includeCandidateName() ? input.candidateName() : "the candidate";

        sb.append("Session facts\n");
        sb.append("- Candidate: ").append(who).append('\n');
        sb.append("- Session length: ").append(TimeFormat.mmss(input.durationMillis())).append('\n');
        sb.append(String.format(Locale.ROOT, "- Automatic risk level: %s (score %.1f)%n",
                input.risk().level(), input.risk().score()));
        sb.append(String.format(Locale.ROOT, "- Risk levels: LOW below %.0f, MODERATE from %.0f, HIGH from %.0f%n",
                input.riskConfig().moderateAt(), input.riskConfig().moderateAt(), input.riskConfig().highAt()));

        sb.append("\nEvent definitions used by the system\n");
        sb.append(String.format(Locale.ROOT, "- NO_FACE: no face visible for at least %.1f s%n",
                input.rules().noFaceGraceMs() / 1000.0));
        sb.append(String.format(Locale.ROOT, "- MULTIPLE_FACES: two or more faces visible for at least %.1f s%n",
                input.rules().multipleFacesGraceMs() / 1000.0));
        sb.append(String.format(Locale.ROOT,
                "- LOOKING_AWAY: head turned more than %.0f degrees sideways or %.0f degrees up or down "
                        + "(relative to the candidate's calibrated position) for at least %.1f s, "
                        + "or the face lost right after such a turn%n",
                input.rules().yawLimitDeg(), input.rules().pitchLimitDeg(), input.rules().lookAwayGraceMs() / 1000.0));

        sb.append("\nTotals\n");
        for (EventType type : EventType.values()) {
            sb.append(String.format(Locale.ROOT, "- %s: %d event(s), %.1f s in total%n", type,
                    input.risk().countOf(type), input.risk().durationOf(type) / 1000.0));
        }

        List<StoredEvent> events = new ArrayList<>(input.events());
        sb.append("\nEvents (time since session start, type, duration, detail)\n");
        if (events.isEmpty()) {
            sb.append("(no events were recorded)\n");
        } else {
            if (events.size() > config.maxEventsInPrompt()) {
                events.sort(Comparator.comparingLong(StoredEvent::durationMillis).reversed());
                events = new ArrayList<>(events.subList(0, config.maxEventsInPrompt()));
                events.sort(Comparator.comparingLong(StoredEvent::startMillis));
                sb.append(String.format(Locale.ROOT, "(only the %d longest of %d events are listed)%n",
                        config.maxEventsInPrompt(), input.events().size()));
            }
            int number = 1;
            for (StoredEvent e : events) {
                sb.append(String.format(Locale.ROOT, "%d. %s %s %.1f s", number++,
                        TimeFormat.mmss(e.startMillis() - input.startedAtMillis()), e.type(), e.durationMillis() / 1000.0));
                if (e.detail() != null && !e.detail().isBlank()) {
                    sb.append(" (").append(e.detail()).append(')');
                }
                sb.append('\n');
            }
        }

        sb.append("\nWrite the report now.\n");
        return sb.toString();
    }
}
