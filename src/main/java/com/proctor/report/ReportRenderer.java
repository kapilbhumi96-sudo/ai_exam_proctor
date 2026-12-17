package com.proctor.report;

import com.proctor.risk.RiskLevel;
import com.proctor.rules.EventType;
import com.proctor.storage.StoredEvent;
import com.proctor.util.TimeFormat;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Builds the report as one self-contained HTML page (no internet needed to view it). Open it in a browser
 * and use Print > Save as PDF for a PDF copy. Pure Java.
 */
public final class ReportRenderer {

    static final String DISCLAIMER = "This report is an automated screening aid. It is not proof of misconduct. "
            + "Any decision must be made by a person after reviewing the situation.";

    private static final DateTimeFormatter TIME =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneId.systemDefault());

    private ReportRenderer() {
    }

    public static String render(ReportInput input, ReportResult result, long generatedAtMillis) {
        StringBuilder h = new StringBuilder();
        h.append("<!DOCTYPE html>\n<html lang=\"en\">\n<head>\n<meta charset=\"utf-8\">\n");
        h.append("<title>Proctoring report, session ").append(input.sessionId()).append("</title>\n");
        h.append("<style>\n");
        h.append("body{font-family:Segoe UI,Arial,sans-serif;max-width:820px;margin:32px auto;padding:0 16px;color:#222;line-height:1.5}\n");
        h.append("h1{font-size:24px;margin:0 0 4px}h2{font-size:18px;margin:24px 0 6px;border-bottom:1px solid #ddd;padding-bottom:4px}\n");
        h.append("table{border-collapse:collapse;width:100%;margin:8px 0}th,td{border:1px solid #ccc;padding:6px 10px;text-align:left;font-size:14px}\n");
        h.append("th{background:#f3f3f3}.badge{display:inline-block;padding:3px 12px;border-radius:12px;color:#fff;font-weight:600}\n");
        h.append(".LOW{background:#1b7f3b}.MODERATE{background:#b36b00}.HIGH{background:#b3261e}\n");
        h.append(".note{color:#555;font-size:13px}.disclaimer{border-left:4px solid #b3261e;background:#fbeeee;padding:8px 12px;margin:20px 0;font-size:14px}\n");
        h.append("@media print{body{margin:0}}\n");
        h.append("</style>\n</head>\n<body>\n");

        h.append("<h1>Proctoring session report</h1>\n");
        h.append("<p class=\"note\">Generated ").append(TIME.format(Instant.ofEpochMilli(generatedAtMillis))).append("</p>\n");

        RiskLevel level = input.risk().level();
        h.append("<table>\n");
        row(h, "Session", "#" + input.sessionId());
        row(h, "Candidate", Html.escape(input.candidateName()));
        row(h, "Started", TIME.format(Instant.ofEpochMilli(input.startedAtMillis())));
        row(h, "Length", TimeFormat.mmss(input.durationMillis()));
        row(h, "Automatic risk", "<span class=\"badge " + level + "\">" + level + "</span> score "
                + String.format(Locale.ROOT, "%.1f", input.risk().score()));
        h.append("</table>\n");

        h.append("<h2>Event totals</h2>\n<table>\n<tr><th>Type</th><th>Events</th><th>Total time</th></tr>\n");
        for (EventType type : EventType.values()) {
            h.append("<tr><td>").append(type.label()).append("</td><td>").append(input.risk().countOf(type))
                    .append("</td><td>").append(String.format(Locale.ROOT, "%.1f s", input.risk().durationOf(type) / 1000.0))
                    .append("</td></tr>\n");
        }
        h.append("</table>\n");

        h.append("<h2>Event log</h2>\n");
        if (input.events().isEmpty()) {
            h.append("<p>No events were recorded.</p>\n");
        } else {
            h.append("<table>\n<tr><th>#</th><th>Time in session</th><th>Type</th><th>Duration</th><th>Detail</th></tr>\n");
            int number = 1;
            for (StoredEvent e : input.events()) {
                h.append("<tr><td>").append(number++).append("</td><td>")
                        .append(TimeFormat.mmss(e.startMillis() - input.startedAtMillis())).append("</td><td>")
                        .append(e.type().label()).append("</td><td>")
                        .append(String.format(Locale.ROOT, "%.1f s", e.durationMillis() / 1000.0)).append("</td><td>")
                        .append(Html.escape(e.detail() == null ? "" : e.detail())).append("</td></tr>\n");
            }
            h.append("</table>\n");
        }

        h.append("<h1 style=\"font-size:20px;margin-top:32px\">Report</h1>\n");
        h.append(SimpleMarkdown.toHtml(result.narrative()));
        h.append("<p class=\"note\">").append(Html.escape(result.note())).append("</p>\n");
        h.append("<div class=\"disclaimer\">").append(Html.escape(DISCLAIMER)).append("</div>\n");
        h.append("</body>\n</html>\n");
        return h.toString();
    }

    private static void row(StringBuilder h, String label, String valueHtml) {
        h.append("<tr><th style=\"width:160px\">").append(label).append("</th><td>").append(valueHtml).append("</td></tr>\n");
    }
}
