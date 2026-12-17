package com.proctor.report;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GeminiReportGeneratorTest {

    private static final String OK_BODY = "{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"## Summary\\nAll good.\"}]}}]}";

    /** Plays back prepared answers (HttpTransport.Response or IOException) and records what was sent. */
    private static final class FakeTransport implements HttpTransport {
        final Deque<Object> script = new ArrayDeque<>();
        int calls;
        String lastUrl;
        Map<String, String> lastHeaders;
        String lastBody;

        FakeTransport(Object... answers) {
            for (Object a : answers) {
                script.add(a);
            }
        }

        @Override
        public Response post(String url, Map<String, String> headers, String body, Duration timeout) throws IOException {
            calls++;
            lastUrl = url;
            lastHeaders = headers;
            lastBody = body;
            Object next = script.poll();
            if (next instanceof IOException e) {
                throw e;
            }
            return (Response) next;
        }
    }

    private static HttpTransport.Response ok() {
        return new HttpTransport.Response(200, OK_BODY);
    }

    private static GeminiReportGenerator generator(FakeTransport transport) {
        return new GeminiReportGenerator(transport, "http://test/v1beta", 3, 0);
    }

    @Test
    void theKeyGoesInTheHeaderAndTheModelInTheUrl() throws Exception {
        FakeTransport transport = new FakeTransport(ok());

        generator(transport).generate(ReportTestData.sampleInput(), ReportTestData.config("KEY123"));

        assertEquals("http://test/v1beta/models/gemini-test:generateContent", transport.lastUrl);
        assertEquals("KEY123", transport.lastHeaders.get("x-goog-api-key"));
        assertFalse(transport.lastUrl.contains("KEY123"));
        assertFalse(transport.lastBody.contains("KEY123"));
    }

    @Test
    void theRequestCarriesTheEventsButNotTheCandidatesName() throws Exception {
        FakeTransport transport = new FakeTransport(ok());

        generator(transport).generate(ReportTestData.sampleInput(), ReportTestData.config("KEY123"));

        assertTrue(transport.lastBody.contains("LOOKING_AWAY"));
        assertFalse(transport.lastBody.contains("asha"));
    }

    @Test
    void returnsTheGeneratedText() throws Exception {
        String text = generator(new FakeTransport(ok())).generate(ReportTestData.sampleInput(), ReportTestData.config("KEY123"));

        assertEquals("## Summary\nAll good.", text);
    }

    @Test
    void retriesATemporaryErrorAndThenSucceeds() throws Exception {
        FakeTransport transport = new FakeTransport(new HttpTransport.Response(429, "{\"error\":{\"message\":\"slow down\"}}"), ok());

        String text = generator(transport).generate(ReportTestData.sampleInput(), ReportTestData.config("KEY123"));

        assertEquals(2, transport.calls);
        assertTrue(text.contains("All good"));
    }

    @Test
    void givesUpAfterTheMaximumAttemptsWithoutShowingTheKey() throws Exception {
        FakeTransport transport = new FakeTransport(new HttpTransport.Response(503, "busy"),
                new HttpTransport.Response(503, "busy"), new HttpTransport.Response(503, "busy"));
        ReportInput input = ReportTestData.sampleInput();

        ReportException e = assertThrows(ReportException.class,
                () -> generator(transport).generate(input, ReportTestData.config("KEY123")));

        assertEquals(3, transport.calls);
        assertTrue(e.getMessage().contains("3 attempts"));
        assertFalse(e.getMessage().contains("KEY123"));
    }

    @Test
    void doesNotRetryAClientError() throws Exception {
        FakeTransport transport = new FakeTransport(
                new HttpTransport.Response(400, "{\"error\":{\"message\":\"API key not valid\"}}"));
        ReportInput input = ReportTestData.sampleInput();

        ReportException e = assertThrows(ReportException.class,
                () -> generator(transport).generate(input, ReportTestData.config("KEY123")));

        assertEquals(1, transport.calls);
        assertTrue(e.getMessage().contains("API key not valid"));
    }

    @Test
    void networkProblemsAreRetried() throws Exception {
        FakeTransport transport = new FakeTransport(new IOException("connection reset"), new IOException("timeout"), ok());

        String text = generator(transport).generate(ReportTestData.sampleInput(), ReportTestData.config("KEY123"));

        assertEquals(3, transport.calls);
        assertTrue(text.contains("All good"));
    }

    @Test
    void refusesToRunWithoutAKey() throws Exception {
        FakeTransport transport = new FakeTransport(ok());
        ReportInput input = ReportTestData.sampleInput();

        assertThrows(ReportException.class, () -> generator(transport).generate(input, ReportTestData.config(null)));
        assertEquals(0, transport.calls);
    }
}
