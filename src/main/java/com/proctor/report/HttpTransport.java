package com.proctor.report;

import java.io.IOException;
import java.time.Duration;
import java.util.Map;

/** Sends one HTTP POST. A separate interface so tests can use a fake instead of the internet. */
public interface HttpTransport {

    record Response(int status, String body) {
    }

    Response post(String url, Map<String, String> headers, String body, Duration timeout) throws IOException;
}
