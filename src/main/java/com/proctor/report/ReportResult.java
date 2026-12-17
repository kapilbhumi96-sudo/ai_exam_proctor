package com.proctor.report;

/**
 * The finished narrative.
 *
 * @param narrative text with "## " headings and "- " bullets
 * @param usedAi    true if the AI model wrote it, false if the fixed-wording generator did
 * @param note      one line saying who wrote it and why (shown at the bottom of the report)
 */
public record ReportResult(String narrative, boolean usedAi, String note) {
}
