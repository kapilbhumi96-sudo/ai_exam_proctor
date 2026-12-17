package com.proctor.report;

/** The report could not be produced (for example the AI service failed). The message is safe to show. */
public class ReportException extends Exception {

    public ReportException(String message) {
        super(message);
    }

    public ReportException(String message, Throwable cause) {
        super(message, cause);
    }
}
