package com.proctor.eval;

import com.proctor.calibration.CalibrationConfig;
import com.proctor.engine.ProctorEngine;
import com.proctor.rules.EventUpdate;
import com.proctor.rules.RuleConfig;

/**
 * Replays a clip's detections through the same ProctorEngine the live app uses, then compares the events
 * it reports with the labels. Face detection (slow) is done once per clip; this step is fast and pure,
 * so it can be repeated for many settings.
 */
public final class ClipEvaluator {

    private ClipEvaluator() {
    }

    public static EvaluationReport evaluate(ClipData clip, RuleConfig rules, CalibrationConfig calibration,
                                            long toleranceMillis) {
        ProctorEngine engine = new ProctorEngine(rules, calibration, ProctorEngine.DEFAULT_SMOOTHING);
        EventCollector collector = new EventCollector();

        long first = 0;
        long last = 0;
        boolean any = false;
        for (TimedFaces frame : clip.frames()) {
            if (!any) {
                first = frame.timestampMillis();
                any = true;
            }
            last = frame.timestampMillis();
            for (EventUpdate update : engine.process(frame.faces(), frame.timestampMillis()).updates()) {
                collector.accept(update);
            }
        }
        for (EventUpdate update : engine.flush(last)) {
            collector.accept(update);
        }

        return Evaluator.evaluate(clip.truth(), collector.events(), toleranceMillis)
                .withVideoMillis(last - first);
    }
}
