package com.proctor.storage;

/**
 * One exam session as saved in the database. Times are epoch milliseconds.
 * While a session is still open, endedAtMillis is -1 and riskLevel is an empty string.
 */
public record SessionRecord(long id, String candidate, long startedAtMillis, long endedAtMillis,
                            double riskScore, String riskLevel) {

    public boolean isOpen() {
        return endedAtMillis < 0;
    }
}
