
package com.proctor.eval;

import com.proctor.calibration.CalibrationConfig;
import com.proctor.detection.YuNetFaceDetector;
import com.proctor.rules.RuleConfig;
import org.bytedeco.javacv.FFmpegFrameGrabber;
import org.bytedeco.javacv.Frame;
import org.bytedeco.javacv.OpenCVFrameConverter;
import org.bytedeco.opencv.opencv_core.Mat;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/**
 * Replays recorded clips through the pipeline and reports how many real events were caught, missed, and
 * how many false alarms there were. It can also try many look-away settings and rank them.
 *
 * Usage (arguments in IntelliJ: Run > Edit Configurations > Program arguments):
 *   testdata                                  every video in the folder that has a .labels.csv next to it
 *   testdata/clip1.mp4 testdata/clip2.mp4     specific clips
 *   yaw=20,25,30 pitch=15,20 away=1500,2000   try these limits (angles in degrees, time in ms)
 *   tolerance=2.0                             seconds of slack when matching events (default 2)
 *   every=2                                   use every 2nd frame (faster)
 *
 * Every clip must start with about 5 seconds of looking at the centre of the screen (calibration).
 */
public final class ReplayRunner {

    private static final CalibrationConfig CALIBRATION = CalibrationConfig.defaults();

    private ReplayRunner() {
    }

    public static void main(String[] args) throws Exception {
        List<Path> inputs = new ArrayList<>();
        RuleConfig base = RuleConfig.defaults();
        double[] yaws = {base.yawLimitDeg()};
        double[] pitches = {base.pitchLimitDeg()};
        long[] graces = {base.lookAwayGraceMs()};
        double toleranceSeconds = 2.0;
        int every = 1;

        for (String arg : args) {
            if (arg.startsWith("yaw=")) {
                yaws = parseDoubles(arg.substring(4));
            } else if (arg.startsWith("pitch=")) {
                pitches = parseDoubles(arg.substring(6));
            } else if (arg.startsWith("away=")) {
                graces = parseLongs(arg.substring(5));
            } else if (arg.startsWith("tolerance=")) {
                toleranceSeconds = Double.parseDouble(arg.substring(10));
            } else if (arg.startsWith("every=")) {
                every = Math.max(1, Integer.parseInt(arg.substring(6)));
            } else {
                inputs.add(Path.of(arg));
            }
        }

        if (inputs.isEmpty()) {
            System.out.println("Usage: ReplayRunner <folder or video files> [yaw=20,25] [pitch=15,20] [away=1500,2000] [tolerance=2.0] [every=2]");
            return;
        }

        long toleranceMillis = Math.round(toleranceSeconds * 1000);

        List<Path> videos = findVideos(inputs);
        if (videos.isEmpty()) {
            System.out.println("No videos with a .labels.csv file next to them were found.");
            return;
        }

        List<ClipData> clips = new ArrayList<>();

        try (YuNetFaceDetector detector = new YuNetFaceDetector()) {
            for (Path video : videos) {
                Path labels = labelsFor(video);

                System.out.println("Reading " + video.getFileName() + " ...");

                List<TimedFaces> frames = extractFrames(video, detector, every);

                clips.add(new ClipData(
                        video.getFileName().toString(),
                        frames,
                        LabelFile.read(labels)
                ));

                System.out.println("  " + frames.size() + " frames analysed");
            }
        }

        List<RuleConfig> configs =
                ConfigSweep.combinations(base, yaws, pitches, graces);

        List<ConfigSweep.Row> rows =
                ConfigSweep.run(clips, configs, CALIBRATION, toleranceMillis);

        if (configs.size() == 1) {
            RuleConfig config = configs.get(0);

            System.out.println();

            System.out.printf(
                    Locale.ROOT,
                    "Settings: yaw limit %.0f, pitch limit %.0f, look-away grace %d ms%n",
                    config.yawLimitDeg(),
                    config.pitchLimitDeg(),
                    config.lookAwayGraceMs()
            );

            for (ClipData clip : clips) {
                System.out.println();
                System.out.println("--- " + clip.name());

                System.out.print(
                        ClipEvaluator.evaluate(
                                clip,
                                config,
                                CALIBRATION,
                                toleranceMillis
                        ).toTable()
                );
            }

            System.out.println();
            System.out.println("=== ALL CLIPS ===");
            System.out.print(rows.get(0).report().toTable());

        } else {
            System.out.println();

            System.out.println(
                    "Settings ranked by total errors (missed + false alarms), best first:"
            );

            System.out.printf(
                    Locale.ROOT,
                    "%5s %6s %9s | %5s %7s %7s %13s %8s%n",
                    "yaw", "pitch", "grace ms", "Real",
                    "Caught", "Missed", "False alarms", "Errors"
            );

            for (ConfigSweep.Row row : rows) {
                EvaluationReport r = row.report();

                System.out.printf(
                        Locale.ROOT,
                        "%5.0f %6.0f %9d | %5d %7d %7d %13d %8d%n",
                        row.config().yawLimitDeg(),
                        row.config().pitchLimitDeg(),
                        row.config().lookAwayGraceMs(),
                        r.totalTruth(),
                        r.totalCaught(),
                        r.totalMissed(),
                        r.totalFalseAlarms(),
                        r.totalErrors()
                );
            }

            System.out.println();
            System.out.println("Best setting in detail:");
            System.out.print(rows.get(0).report().toTable());
        }
    }

    private static List<TimedFaces> extractFrames(
            Path video,
            YuNetFaceDetector detector,
            int every
    ) throws Exception {

        List<TimedFaces> frames = new ArrayList<>();

        try (
                FFmpegFrameGrabber grabber =
                        new FFmpegFrameGrabber(video.toFile());

                OpenCVFrameConverter.ToMat converter =
                        new OpenCVFrameConverter.ToMat()
        ) {

            // Start reading the video using FFmpeg
            grabber.start();

            // Read video information
            double fps = grabber.getFrameRate();
            int width = grabber.getImageWidth();
            int height = grabber.getImageHeight();
            long totalFrames = grabber.getLengthInFrames();

            System.out.println("Video details:");
            System.out.println("FPS: " + fps);
            System.out.println("Width: " + width);
            System.out.println("Height: " + height);
            System.out.println("Total frames: " + totalFrames);

            // Use 30 FPS if the video does not provide a valid FPS
            if (Double.isNaN(fps) || fps < 1) {
                fps = 30;
            }

            long index = 0;
            Frame frame;

            while (true) {

                // Grab the next frame
                frame = grabber.grabImage();

                // Stop when there are no more image frames
                if (frame == null) {
                    break;
                }

                // Ignore frames without image data
                if (frame.image == null) {
                    index++;
                    continue;
                }

                // Process only every 'every' frame
                if (index % every == 0) {

                    Mat mat = converter.convert(frame);

                    if (mat != null && !mat.empty()) {

                        long timestamp = Math.round(
                                index * 1000.0 / fps
                        );

                        frames.add(
                                new TimedFaces(
                                        timestamp,
                                        detector.detect(mat)
                                )
                        );
                    }
                }

                index++;
            }

            System.out.println("Frames processed: " + frames.size());
        }

        return frames;
    }

    private static List<Path> findVideos(List<Path> inputs) throws IOException {
        List<Path> videos = new ArrayList<>();

        for (Path input : inputs) {
            if (Files.isDirectory(input)) {
                try (Stream<Path> files = Files.list(input)) {
                    files.filter(ReplayRunner::isVideo)
                            .sorted()
                            .forEach(videos::add);
                }
            } else {
                videos.add(input);
            }
        }

        List<Path> usable = new ArrayList<>();

        for (Path video : videos) {
            if (Files.exists(labelsFor(video))) {
                usable.add(video);
            } else {
                System.out.println(
                        "Skipping " + video.getFileName()
                                + ": no " + labelsFor(video).getFileName()
                                + " next to it"
                );
            }
        }

        return usable;
    }

    private static boolean isVideo(Path path) {
        String name = path.getFileName()
                .toString()
                .toLowerCase(Locale.ROOT);

        return name.endsWith(".mp4")
                || name.endsWith(".avi")
                || name.endsWith(".mov")
                || name.endsWith(".mkv")
                || name.endsWith(".webm");
    }

    private static Path labelsFor(Path video) {
        String name = video.getFileName().toString();

        int dot = name.lastIndexOf('.');
        String stem = dot > 0 ? name.substring(0, dot) : name;

        File parent = video.toAbsolutePath().getParent().toFile();

        return new File(parent, stem + ".labels.csv").toPath();
    }

    private static double[] parseDoubles(String csv) {
        String[] parts = csv.split(",");
        double[] values = new double[parts.length];

        for (int i = 0; i < parts.length; i++) {
            values[i] = Double.parseDouble(parts[i].trim());
        }

        return values;
    }

    private static long[] parseLongs(String csv) {
        String[] parts = csv.split(",");
        long[] values = new long[parts.length];

        for (int i = 0; i < parts.length; i++) {
            values[i] = Long.parseLong(parts[i].trim());
        }

        return values;
    }
}
