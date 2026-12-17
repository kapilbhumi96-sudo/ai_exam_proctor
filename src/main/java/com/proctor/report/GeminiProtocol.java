package com.proctor.report;

import java.util.List;
import java.util.Map;

/** Builds the Gemini generateContent request and reads its response. Pure Java, no network. */
final class GeminiProtocol {

    private GeminiProtocol() {
    }

    static String buildRequest(String systemPrompt, String userPrompt) {
        return "{\"system_instruction\":{\"parts\":[{\"text\":" + MiniJson.quote(systemPrompt) + "}]},"
                + "\"contents\":[{\"role\":\"user\",\"parts\":[{\"text\":" + MiniJson.quote(userPrompt) + "}]}]}";
    }

    /** Returns the generated text, or throws ReportException with a readable reason. */
    static String parseResponse(String json) throws ReportException {
        Map<String, Object> root;
        try {
            root = asMap(MiniJson.parse(json));
        } catch (IllegalArgumentException e) {
            throw new ReportException("The AI service returned something that is not valid JSON.", e);
        }
        if (root == null) {
            throw new ReportException("The AI service returned an unexpected answer.");
        }
        if (root.get("error") != null) {
            throw new ReportException("The AI service reported an error: " + errorMessage(json));
        }

        List<Object> candidates = asList(root.get("candidates"));
        if (candidates == null || candidates.isEmpty()) {
            Map<String, Object> feedback = asMap(root.get("promptFeedback"));
            Object reason = feedback == null ? null : feedback.get("blockReason");
            throw new ReportException(reason != null
                    ? "The AI service blocked the request (" + reason + ")."
                    : "The AI service returned no answer.");
        }

        Map<String, Object> first = asMap(candidates.get(0));
        Map<String, Object> content = first == null ? null : asMap(first.get("content"));
        List<Object> parts = content == null ? null : asList(content.get("parts"));
        StringBuilder text = new StringBuilder();
        if (parts != null) {
            for (Object part : parts) {
                Map<String, Object> p = asMap(part);
                if (p != null && p.get("text") instanceof String s && !Boolean.TRUE.equals(p.get("thought"))) {
                    text.append(s);
                }
            }
        }
        String result = text.toString().trim();
        if (result.isEmpty()) {
            Object finish = first == null ? null : first.get("finishReason");
            throw new ReportException("The AI service returned an empty answer" + (finish == null ? "." : " (" + finish + ")."));
        }
        return result;
    }

    /** A short, single-line description of an error response body. */
    static String errorMessage(String body) {
        try {
            Map<String, Object> root = asMap(MiniJson.parse(body));
            Map<String, Object> error = root == null ? null : asMap(root.get("error"));
            if (error != null && error.get("message") instanceof String message) {
                return shorten(message);
            }
        } catch (IllegalArgumentException ignored) {
            // not JSON: fall through to the raw text
        }
        return shorten(body == null ? "" : body);
    }

    private static String shorten(String s) {
        String oneLine = s.replaceAll("\\s+", " ").trim();
        return oneLine.length() > 200 ? oneLine.substring(0, 200) + "..." : oneLine;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> asMap(Object o) {
        return o instanceof Map<?, ?> ? (Map<String, Object>) o : null;
    }

    @SuppressWarnings("unchecked")
    private static List<Object> asList(Object o) {
        return o instanceof List<?> ? (List<Object>) o : null;
    }
}
