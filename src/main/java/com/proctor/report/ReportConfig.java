package com.proctor.report;

import java.util.Map;

/**
 * Settings for report generation.
 *
 * @param apiKey               Gemini API key, or null if none is set (then reports are written by rules)
 * @param model                Gemini model name
 * @param timeoutSeconds       how long to wait for the AI service
 * @param includeCandidateName send the candidate's name to the AI service (default: no)
 * @param maxEventsInPrompt    at most this many events are sent (the longest ones, if there are more)
 */
public record ReportConfig(String apiKey, String model, int timeoutSeconds,
                           boolean includeCandidateName, int maxEventsInPrompt) {

    public static final String DEFAULT_MODEL = "gemini-3.5-flash";

    public ReportConfig {
        if (model == null || model.isBlank()) {
            throw new IllegalArgumentException("model must not be empty");
        }
        if (timeoutSeconds < 1 || maxEventsInPrompt < 1) {
            throw new IllegalArgumentException("timeoutSeconds and maxEventsInPrompt must be >= 1");
        }
        if (apiKey != null && apiKey.isBlank()) {
            apiKey = null;
        }
    }

    /**
     * Reads settings from environment variables:
     * GEMINI_API_KEY, GEMINI_MODEL (default gemini-3.5-flash), PROCTOR_REPORT_INCLUDE_NAME (true/false).
     * The key is never stored in code or in Git.
     */
    public static ReportConfig fromEnvironment(Map<String, String> env) {
        String key = env.get("GEMINI_API_KEY");
        String model = env.get("GEMINI_MODEL");
        boolean includeName = "true".equalsIgnoreCase(env.getOrDefault("PROCTOR_REPORT_INCLUDE_NAME", "false").trim());
        return new ReportConfig(key == null ? null : key.trim(),
                model == null || model.isBlank() ? DEFAULT_MODEL : model.trim(), 60, includeName, 60);
    }

    public boolean hasApiKey() {
        return apiKey != null;
    }

    /** The key is hidden so it never shows up in logs. */
    @Override
    public String toString() {
        return "ReportConfig[apiKey=" + (apiKey == null ? "none" : "***") + ", model=" + model
                + ", timeoutSeconds=" + timeoutSeconds + ", includeCandidateName=" + includeCandidateName
                + ", maxEventsInPrompt=" + maxEventsInPrompt + "]";
    }
}
