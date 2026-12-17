package com.proctor.report;

import com.proctor.risk.RiskConfig;
import com.proctor.rules.RuleConfig;
import com.proctor.storage.EventStore;
import com.proctor.storage.SessionRecord;
import com.proctor.storage.SqliteEventStore;

import java.awt.Desktop;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Creates the HTML report for a saved session. Used by the app at the end of a session, and as a stand-alone
 * tool: run ReportRunner from IntelliJ to make a report for the newest session (or pass a session number, and
 * optionally a database path). The report is written to reports/session-N.html.
 */
public final class ReportRunner {

    /** The written file and how the text was produced. */
    public record Generated(Path file, ReportResult result) {
    }

    private ReportRunner() {
    }

    public static Generated generateAndSave(EventStore store, long sessionId, ReportConfig config, Path outputDir)
            throws ReportException, IOException {
        ReportService service = new ReportService(new GeminiReportGenerator(new JavaHttpTransport()),
                new RuleBasedReportGenerator());
        return generateAndSave(store, sessionId, config, outputDir, service, System.currentTimeMillis());
    }

    static Generated generateAndSave(EventStore store, long sessionId, ReportConfig config, Path outputDir,
                                     ReportService service, long nowMillis) throws ReportException, IOException {
        ReportInput input = ReportInputBuilder.build(store, sessionId, RuleConfig.defaults(), RiskConfig.defaults());
        ReportResult result = service.generate(input, config);
        String html = ReportRenderer.render(input, result, nowMillis);

        Files.createDirectories(outputDir);
        Path file = outputDir.resolve("session-" + sessionId + ".html");
        Files.writeString(file, html, StandardCharsets.UTF_8);
        return new Generated(file, result);
    }

    /** Opens the file in the default browser, if this computer allows it. */
    public static void openInBrowser(Path file) {
        try {
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                Desktop.getDesktop().browse(file.toUri());
            }
        } catch (IOException | RuntimeException e) {
            System.err.println("Could not open the browser: " + e.getMessage());
        }
    }

    public static void main(String[] args) throws Exception {
        Path db = args.length > 1 ? Path.of(args[1]) : Path.of("data", "proctor.db");
        if (!Files.exists(db)) {
            System.out.println("No database found at " + db.toAbsolutePath());
            return;
        }
        ReportConfig config = ReportConfig.fromEnvironment(System.getenv());
        System.out.println("Settings: " + config);

        try (SqliteEventStore store = SqliteEventStore.open(db)) {
            List<SessionRecord> sessions = store.sessions();
            if (sessions.isEmpty()) {
                System.out.println("No sessions saved yet.");
                return;
            }
            long sessionId = args.length > 0 ? Long.parseLong(args[0]) : sessions.get(0).id();
            Generated generated = generateAndSave(store, sessionId, config, Path.of("reports"));
            System.out.println(generated.result().note());
            System.out.println("Report written to " + generated.file().toAbsolutePath());
            openInBrowser(generated.file());
        } catch (ReportException e) {
            System.out.println(e.getMessage());
        }
    }
}
