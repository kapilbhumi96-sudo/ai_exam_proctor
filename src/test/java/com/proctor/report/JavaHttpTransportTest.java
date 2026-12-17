package com.proctor.report;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Runs the real transport against a small web server on this computer. */
class JavaHttpTransportTest {

    private static HttpServer server(int status, String fixedBody) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", exchange -> {
            String received = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            String header = exchange.getRequestHeaders().getFirst("x-test");
            String reply = fixedBody != null ? fixedBody : "method=" + exchange.getRequestMethod() + ";header=" + header + ";body=" + received;
            byte[] bytes = reply.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, bytes.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(bytes);
            }
        });
        server.start();
        return server;
    }

    private static String url(HttpServer server) {
        return "http://127.0.0.1:" + server.getAddress().getPort() + "/test";
    }

    @Test
    void sendsAPostWithHeadersAndBodyAndReadsTheAnswer() throws Exception {
        HttpServer server = server(200, null);
        try {
            HttpTransport.Response r = new JavaHttpTransport().post(url(server), Map.of("x-test", "abc"),
                    "{\"hello\":\"w\u00f6rld\"}", Duration.ofSeconds(5));

            assertEquals(200, r.status());
            assertTrue(r.body().contains("method=POST"));
            assertTrue(r.body().contains("header=abc"));
            assertTrue(r.body().contains("{\"hello\":\"w\u00f6rld\"}"));
        } finally {
            server.stop(0);
        }
    }

    @Test
    void passesErrorStatusesThroughWithTheirBody() throws Exception {
        HttpServer server = server(500, "oops");
        try {
            HttpTransport.Response r = new JavaHttpTransport().post(url(server), Map.of(), "{}", Duration.ofSeconds(5));

            assertEquals(500, r.status());
            assertEquals("oops", r.body());
        } finally {
            server.stop(0);
        }
    }

    @Test
    void aServerThatIsNotThereIsAnIoException() throws Exception {
        HttpServer server = server(200, "x");
        String address = url(server);
        server.stop(0);

        assertThrows(IOException.class,
                () -> new JavaHttpTransport().post(address, Map.of(), "{}", Duration.ofSeconds(2)));
    }
}
