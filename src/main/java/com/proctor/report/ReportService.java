package com.proctor.report;

/**
 * Chooses how to write a report. The AI model is used only when there is something to report and an API key
 * is set. If the AI service fails for any reason, the fixed-wording generator is used instead, so a report is
 * always produced.
 */
public class ReportService {

    private final ReportGenerator ai;
    private final RuleBasedReportGenerator fallback;

    public ReportService(ReportGenerator ai, RuleBasedReportGenerator fallback) {
        this.ai = ai;
        this.fallback = fallback;
    }

    public ReportResult generate(ReportInput input, ReportConfig config) {
        if (input.events().isEmpty()) {
            return new ReportResult(fallback.generate(input, config), false,
                    "No events were recorded, so the report was written by fixed rules and no AI service was used.");
        }
        if (!config.hasApiKey()) {
            return new ReportResult(fallback.generate(input, config), false,
                    "No API key is set (GEMINI_API_KEY), so the report was written by fixed rules.");
        }
        try {
            return new ReportResult(ai.generate(input, config), true,
                    "Written by the AI model " + config.model() + " from the event summary. Review it before relying on it.");
        } catch (ReportException e) {
            return new ReportResult(fallback.generate(input, config), false,
                    "The AI service could not be used (" + e.getMessage() + ") so the report was written by fixed rules.");
        }
    }
}
