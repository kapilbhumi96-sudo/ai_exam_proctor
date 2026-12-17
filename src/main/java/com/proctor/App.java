package com.proctor;

import com.proctor.calibration.CalibrationConfig;
import com.proctor.capture.CaptureConfig;
import com.proctor.capture.FramePacket;
import com.proctor.capture.WebcamCapture;
import com.proctor.detection.FaceResult;
import com.proctor.detection.YuNetFaceDetector;
import com.proctor.engine.ProctorEngine;
import com.proctor.risk.RiskConfig;
import com.proctor.risk.RiskResult;
import com.proctor.report.ReportConfig;
import com.proctor.report.ReportRunner;
import com.proctor.risk.RiskTracker;
import com.proctor.rules.EventType;
import com.proctor.rules.EventUpdate;
import com.proctor.rules.RuleConfig;
import com.proctor.storage.EventStore;
import com.proctor.storage.InMemoryEventStore;
import com.proctor.storage.SqliteEventStore;
import com.proctor.ui.FaceOverlay;
import com.proctor.ui.PreviewWindow;
import com.proctor.util.FpsMeter;
import com.proctor.util.TimeFormat;
import org.bytedeco.javacv.Frame;
import org.bytedeco.javacv.Java2DFrameConverter;
import org.bytedeco.javacv.OpenCVFrameConverter;

import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Week 7 entry point: webcam -> face detection -> ProctorEngine (calibration, pose, rules) -> risk, panel, database.
 * The decision logic lives in ProctorEngine, which the replay tool (eval.ReplayRunner) shares.
 */
public class App {

    private static final Path DB_PATH = Path.of("data", "proctor.db");

    public static void main(String[] args) throws Exception {
        CaptureConfig config = CaptureConfig.defaults();
        AtomicBoolean windowOpen = new AtomicBoolean(true);

        YuNetFaceDetector detector;
        try {
            detector = new YuNetFaceDetector();
        } catch (IOException e) {
            System.err.println("Could not start face detector: " + e.getMessage());
            System.exit(1);
            return;
        }

        String candidate = askCandidateName();
        EventStore store = openStore();

        PreviewWindow window = new PreviewWindow("AI Proctor - Week 7: Reports", () -> windowOpen.set(false));
        SwingUtilities.invokeAndWait(() -> window.setVisible(true));

        FpsMeter fpsMeter = new FpsMeter();
        ProctorEngine engine = new ProctorEngine(RuleConfig.defaults(), CalibrationConfig.defaults(),
                ProctorEngine.DEFAULT_SMOOTHING);
        window.sessionPanel().setRecalibrateAction(engine::requestRecalibration);
        RiskTracker risk = new RiskTracker(RiskConfig.defaults());

        long sessionId = -1;
        long sessionStart = -1;
        long lastTimestamp = 0;
        String lastRiskText = "";

        try (detector;
             store;
             WebcamCapture capture = new WebcamCapture(config);
             OpenCVFrameConverter.ToMat toFrame = new OpenCVFrameConverter.ToMat();
             Java2DFrameConverter toImage = new Java2DFrameConverter()) {

            capture.start();

            while (windowOpen.get()) {
                FramePacket packet = capture.queue().poll(200, TimeUnit.MILLISECONDS);

                if (packet == null) {
                    if (!capture.isRunning()) {
                        window.showStatus("Camera stopped: " + capture.lastError());
                        break;
                    }
                    continue;
                }

                try (packet) {
                    long now = packet.timestampMillis();
                    if (sessionStart < 0) {
                        sessionStart = now;
                        sessionId = store.openSession(candidate, now);
                    }
                    lastTimestamp = now;

                    long start = System.nanoTime();
                    List<FaceResult> faces = detector.detect(packet.mat());
                    long detectMs = (System.nanoTime() - start) / 1_000_000;

                    // All decisions (main face, pose, calibration, rules) happen in the engine.
                    ProctorEngine.Output out = engine.process(faces, now);

                    FaceOverlay.draw(packet.mat(), faces);
                    if (out.mainFace().isPresent() && out.pose().isPresent()) {
                        FaceOverlay.drawPose(packet.mat(), out.mainFace().get(), out.pose().get());
                    }

                    if (out.message().isPresent()) {
                        String line = "[" + TimeFormat.mmss(now - sessionStart) + "] " + out.message().get();
                        System.out.println(line);
                        window.sessionPanel().appendLine(line);
                    }
                    for (EventUpdate update : out.updates()) {
                        handleUpdate(update, sessionStart, sessionId, store, risk, window);
                    }

                    if (out.banner().isPresent()) {
                        FaceOverlay.drawNotice(packet.mat(), out.banner().get());
                    } else {
                        FaceOverlay.drawAlerts(packet.mat(), out.active());
                    }

                    // Risk score, including events that are still running.
                    RiskResult snapshot = risk.snapshot(out.activeStarts(), now);
                    String riskText = snapshot.summaryLine() + snapshot.totalEvents();
                    if (!riskText.equals(lastRiskText)) {
                        window.sessionPanel().setRisk(snapshot);
                        lastRiskText = riskText;
                    }

                    Frame frame = toFrame.convert(packet.mat());
                    BufferedImage copy = copyOf(toImage.convert(frame)); // converter may reuse its buffer

                    fpsMeter.tick();
                    String poseText = out.pose().map(p -> String.format(Locale.ROOT,
                            "yaw %+.0f pitch %+.0f roll %+.0f", p.yaw(), p.pitch(), p.roll())).orElse("no pose");
                    String status = String.format(Locale.ROOT, "faces %d | %s | %.1f FPS | detect %d ms | dropped %d",
                            faces.size(), poseText, fpsMeter.fps(), detectMs, capture.queue().droppedCount());
                    window.showFrame(copy, status);
                }
            }

            // Session over: close any event that is still running, then save the final result.
            if (sessionId >= 0) {
                for (EventUpdate update : engine.flush(lastTimestamp)) {
                    handleUpdate(update, sessionStart, sessionId, store, risk, window);
                }
                RiskResult finalRisk = risk.snapshot(Map.of(), lastTimestamp);
                try {
                    store.closeSession(sessionId, lastTimestamp, finalRisk);
                } catch (RuntimeException e) {
                    System.err.println("Could not save the session summary: " + e.getMessage());
                }
                showSummary(candidate, sessionId, sessionStart, lastTimestamp, finalRisk);
                offerReport(store, sessionId);
            }
        }

        System.exit(0);
    }

    /** Console line, side-panel line, risk tracking and saving for one event update. */
    private static void handleUpdate(EventUpdate update, long sessionStart, long sessionId,
                                     EventStore store, RiskTracker risk, PreviewWindow window) {
        String when = TimeFormat.mmss(update.atMillis() - sessionStart);
        String line;
        if (update.kind() == EventUpdate.Kind.STARTED) {
            line = String.format(Locale.ROOT, "[%s] START %s", when, update.type().label());
        } else {
            line = String.format(Locale.ROOT, "[%s] END %s after %.1f s %s", when, update.type().label(),
                    update.durationMillis() / 1000.0, update.detail()).trim();
            risk.recordEnded(update);
            try {
                store.saveEvent(sessionId, update);
            } catch (RuntimeException e) {
                System.err.println("Could not save an event: " + e.getMessage());
            }
        }
        System.out.println(line);
        window.sessionPanel().appendLine(line);
    }

    private static void showSummary(String candidate, long sessionId, long startMillis, long endMillis, RiskResult result) {
        String text = String.format(Locale.ROOT,
                "Candidate: %s%nDuration: %s%n%s%n%nNo face: %d (%.0f s)%nMultiple faces: %d (%.0f s)%nLooking away: %d (%.0f s)%n%nSaved as session #%d in %s",
                candidate, TimeFormat.mmss(endMillis - startMillis), result.summaryLine(),
                result.countOf(EventType.NO_FACE), result.durationOf(EventType.NO_FACE) / 1000.0,
                result.countOf(EventType.MULTIPLE_FACES), result.durationOf(EventType.MULTIPLE_FACES) / 1000.0,
                result.countOf(EventType.LOOKING_AWAY), result.durationOf(EventType.LOOKING_AWAY) / 1000.0,
                sessionId, DB_PATH.toAbsolutePath());
        System.out.println();
        System.out.println("=== Session summary ===");
        System.out.println(text);
        JOptionPane.showMessageDialog(null, text, "Session summary", JOptionPane.INFORMATION_MESSAGE);
    }

    /** Asks whether to create the report for this session, then writes it and opens it in the browser. */
    private static void offerReport(EventStore store, long sessionId) {
        int answer = JOptionPane.showConfirmDialog(null,
                "Create the report for this session?\n(If a GEMINI_API_KEY is set, only an event summary is sent: no video, no name.)",
                "Report", JOptionPane.YES_NO_OPTION);
        if (answer != JOptionPane.YES_OPTION) {
            return;
        }
        try {
            ReportRunner.Generated generated = ReportRunner.generateAndSave(store, sessionId,
                    ReportConfig.fromEnvironment(System.getenv()), Path.of("reports"));
            System.out.println(generated.result().note());
            System.out.println("Report written to " + generated.file().toAbsolutePath());
            ReportRunner.openInBrowser(generated.file());
        } catch (Exception e) {
            System.err.println("Could not create the report: " + e.getMessage());
        }
    }

    private static String askCandidateName() throws Exception {
        final String[] answer = {null};
        SwingUtilities.invokeAndWait(() -> answer[0] = JOptionPane.showInputDialog(
                null, "Candidate name or ID:", "AI Proctor", JOptionPane.QUESTION_MESSAGE));
        String name = answer[0] == null ? "" : answer[0].trim();
        return name.isEmpty() ? "unknown" : name;
    }

    /** Opens the SQLite database; if that fails, keeps going with a temporary in-memory store. */
    private static EventStore openStore() {
        try {
            EventStore store = SqliteEventStore.open(DB_PATH);
            System.out.println("Saving sessions to " + DB_PATH.toAbsolutePath());
            return store;
        } catch (RuntimeException e) {
            System.err.println("WARNING: could not open the database (" + e.getMessage()
                    + "). Events will NOT be saved after this run.");
            return new InMemoryEventStore();
        }
    }

    private static BufferedImage copyOf(BufferedImage src) {
        BufferedImage copy = new BufferedImage(src.getWidth(), src.getHeight(), BufferedImage.TYPE_3BYTE_BGR);
        Graphics2D g = copy.createGraphics();
        g.drawImage(src, 0, 0, null);
        g.dispose();
        return copy;
    }
}
