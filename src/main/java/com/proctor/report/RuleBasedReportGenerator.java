package com.proctor.report;

import com.proctor.rules.EventType;
import com.proctor.storage.StoredEvent;
import com.proctor.util.TimeFormat;

import java.util.Locale;

/**
 * Writes the report from the facts alone, with fixed wording. It needs no internet and no API key, so a
 * report is always available, and it is the fallback when the AI service cannot be used. Pure Java.
 */
public class RuleBasedReportGenerator implements ReportGenerator {

    @Override
    public String generate(ReportInput input, ReportConfig config) {
        StringBuilder sb = new StringBuilder();

        sb.append("## Summary\n");
        sb.append(String.format(Locale.ROOT,
                "The session lasted %s. The automatic risk level is %s (score %.1f). %s%n%n",
                TimeFormat.mmss(input.durationMillis()), input.risk().level(), input.risk().score(),
                input.events().isEmpty()
                        ? "No events were recorded."
                        : input.risk().totalEvents() + " event(s) were recorded."));

        sb.append("## Key observations\n");
        if (input.events().isEmpty()) {
            sb.append("- The system did not report any no-face, multiple-faces or looking-away events.\n");
        }
        for (EventType type : EventType.values()) {
            int count = input.risk().countOf(type);
            if (count == 0) {
                continue;
            }
            StoredEvent longest = null;
            for (StoredEvent e : input.events()) {
                if (e.type() == type && (longest == null || e.durationMillis() > longest.durationMillis())) {
                    longest = e;
                }
            }
            sb.append(String.format(Locale.ROOT, "- %s: %d event(s), %.1f s in total; the longest lasted %.1f s, starting at %s.%n",
                    describe(type), count, input.risk().durationOf(type) / 1000.0,
                    longest.durationMillis() / 1000.0, TimeFormat.mmss(longest.startMillis() - input.startedAtMillis())));
        }
        sb.append('\n');

        sb.append("## Risk assessment\n");
        sb.append(String.format(Locale.ROOT,
                "- The score adds points for every event, more for longer and more serious ones. "
                        + "Levels: LOW below %.0f, MODERATE from %.0f, HIGH from %.0f.%n",
                input.riskConfig().moderateAt(), input.riskConfig().moderateAt(), input.riskConfig().highAt()));
        sb.append("- ").append(meaning(input)).append("\n\n");

        sb.append("## Suggested review steps\n");
        if (input.events().isEmpty()) {
            sb.append("- No follow-up is needed based on this data alone.\n");
        } else {
            sb.append("- Compare the event times with the invigilator's own notes for this session.\n");
            sb.append("- Consider ordinary explanations first, such as reading the question paper, camera position or lighting.\n");
            sb.append("- Decide on any follow-up according to the exam rules, after a human has reviewed the situation.\n");
        }
        sb.append('\n');

        sb.append("## Limitations\n");
        sb.append("- Detection is automatic and can be wrong, for example in poor light or with glasses.\n");
        sb.append("- Objects such as phones, sound, and the candidate's screen are not monitored.\n");
        sb.append("- No video is stored, so the events cannot be replayed afterwards.\n");
        sb.append("- A score is a reason to look closer, not proof of misconduct.\n");
        return sb.toString();
    }

    private static String describe(EventType type) {
        return switch (type) {
            case NO_FACE -> "No face visible";
            case MULTIPLE_FACES -> "More than one face visible";
            case LOOKING_AWAY -> "Looking away from the screen";
        };
    }

    private static String meaning(ReportInput input) {
        return switch (input.risk().level()) {
            case LOW -> "LOW means few or short events. This session does not call for action on its own.";
            case MODERATE -> "MODERATE means the events are worth a quick look by a human.";
            case HIGH -> "HIGH means a human should review this session before any decision is made.";
        };
    }
}
