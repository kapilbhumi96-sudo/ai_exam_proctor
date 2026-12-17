package com.proctor.report;

/** Turns a session into the report text (sections with "## " headings and "- " bullet points). */
public interface ReportGenerator {

    String generate(ReportInput input, ReportConfig config) throws ReportException;
}
