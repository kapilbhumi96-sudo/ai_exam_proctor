package com.proctor.eval;

import com.proctor.calibration.CalibrationConfig;
import com.proctor.rules.RuleConfig;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/** Tries many look-away settings on the same clips and ranks them by total errors. Pure Java. */
public final class ConfigSweep {

    /** One tried setting and its combined result over all clips. */
    public record Row(RuleConfig config, EvaluationReport report) {
    }

    private ConfigSweep() {
    }

    /** Every combination of the given yaw limits, pitch limits and look-away grace periods. */
    public static List<RuleConfig> combinations(RuleConfig base, double[] yawLimits, double[] pitchLimits,
                                                long[] graceMillis) {
        List<RuleConfig> configs = new ArrayList<>();
        for (double yaw : yawLimits) {
            for (double pitch : pitchLimits) {
                for (long grace : graceMillis) {
                    configs.add(base.withLookAway(yaw, pitch, grace));
                }
            }
        }
        return configs;
    }

    /** Fewest total errors first; ties go to fewer false alarms. */
    public static List<Row> run(List<ClipData> clips, List<RuleConfig> configs,
                                CalibrationConfig calibration, long toleranceMillis) {
        List<Row> rows = new ArrayList<>();
        for (RuleConfig config : configs) {
            EvaluationReport total = new EvaluationReport(Map.of(), 0);
            for (ClipData clip : clips) {
                total = total.merge(ClipEvaluator.evaluate(clip, config, calibration, toleranceMillis));
            }
            rows.add(new Row(config, total));
        }
        rows.sort(Comparator.<Row>comparingInt(r -> r.report().totalErrors())
                .thenComparingInt(r -> r.report().totalFalseAlarms()));
        return rows;
    }
}
