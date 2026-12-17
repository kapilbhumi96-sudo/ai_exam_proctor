package com.proctor.report;

import java.io.IOException;
import java.time.Duration;
import java.util.Map;

/**
 * Writes the report with the Gemini API (generateContent). The API key goes in a request header and is never
 * written to the console or to any file. Temporary failures (HTTP 429, 500, 502, 503, 504, network errors)
 * are retried a few times.
 */
public class GeminiReportGenerator implements ReportGenerator {

    static final String DEFAULT_BASE_URL = "https://generativelanguage.googleapis.com/v1beta";

    private final HttpTransport transport;
    private final String baseUrl;
    private final int maxAttempts;
    private final long backoffMillis;

    public GeminiReportGenerator(HttpTransport transport) {
        this(transport, DEFAULT_BASE_URL, 3, 2000);
    }

    GeminiReportGenerator(HttpTransport transport, String baseUrl, int maxAttempts, long backoffMillis) {
        this.transport = transport;
        this.baseUrl = baseUrl;
        this.maxAttempts = maxAttempts;
        this.backoffMillis = backoffMillis;
    }

    @Override
    public String generate(ReportInput input, ReportConfig config) throws ReportException {
        if (!config.hasApiKey()) {
            throw new ReportException("No API key is set (environment variable GEMINI_API_KEY).");
        }
        String body = GeminiProtocol.buildRequest(PromptBuilder.systemPrompt(), PromptBuilder.userPrompt(input, config));
        String url = baseUrl + "/models/" + config.model() + ":generateContent";
        Map<String, String> headers = Map.of("x-goog-api-key", config.apiKey(), "Content-Type", "application/json");

        String lastProblem = "no attempt was made";
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            try {
                HttpTransport.Response response = transport.post(url, headers, body, Duration.ofSeconds(config.timeoutSeconds()));
                if (response.status() == 200) {
                    return GeminiProtocol.parseResponse(response.body());
                }
                String message = GeminiProtocol.errorMessage(response.body());
                lastProblem = "HTTP " + response.status() + (message.isEmpty() ? "" : ": " + message);
                if (!isTemporary(response.status())) {
                    throw new ReportException("The AI service refused the request (" + lastProblem + ").");
                }
            } catch (IOException e) {
                lastProblem = "network problem: " + e.getMessage();
            }
            if (attempt < maxAttempts) {
                pause(backoffMillis * attempt);
            }
        }
        throw new ReportException("The AI service did not answer after " + maxAttempts + " attempts (" + lastProblem + ").");
    }

    private static boolean isTemporary(int status) {
        return status == 429 || status == 500 || status == 502 || status == 503 || status == 504;
    }

    private static void pause(long millis) throws ReportException {
        if (millis <= 0) {
            return;
        }
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ReportException("The report was interrupted.", e);
        }
    }
}
