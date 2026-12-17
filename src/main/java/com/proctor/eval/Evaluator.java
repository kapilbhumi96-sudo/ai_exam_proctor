package com.proctor.eval;

import com.proctor.rules.EventType;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;

/**
 * Compares what really happened with what the app reported.
 *
 * A real event counts as caught if the app reported an event of the same type whose time span overlaps
 * it (allowing a tolerance on both sides). Each reported event can match only one real event.
 * Reported events that match nothing are false alarms. Pure Java.
 */
public final class Evaluator {

    private Evaluator() {
    }

    public static EvaluationReport evaluate(List<GroundTruthEvent> truth, List<DetectedEvent> detected,
                                            long toleranceMillis) {
        EnumMap<EventType, EvaluationReport.TypeStats> result = new EnumMap<>(EventType.class);

        for (EventType type : EventType.values()) {
            List<GroundTruthEvent> realOfType = new ArrayList<>();
            for (GroundTruthEvent g : truth) {
                if (g.type() == type) {
                    realOfType.add(g);
                }
            }
            realOfType.sort(Comparator.comparingLong(GroundTruthEvent::startMillis));

            List<DetectedEvent> reportedOfType = new ArrayList<>();
            for (DetectedEvent d : detected) {
                if (d.type() == type) {
                    reportedOfType.add(d);
                }
            }
            reportedOfType.sort(Comparator.comparingLong(DetectedEvent::startMillis));

            boolean[] used = new boolean[reportedOfType.size()];
            int caught = 0;
            long delay = 0;
            for (GroundTruthEvent real : realOfType) {
                for (int i = 0; i < reportedOfType.size(); i++) {
                    DetectedEvent d = reportedOfType.get(i);
                    boolean overlaps = d.startMillis() <= real.endMillis() + toleranceMillis
                            && d.endMillis() >= real.startMillis() - toleranceMillis;
                    if (!used[i] && overlaps) {
                        used[i] = true;
                        caught++;
                        delay += Math.max(0, d.alertMillis() - real.startMillis());
                        break;
                    }
                }
            }
            int falseAlarms = 0;
            for (boolean u : used) {
                if (!u) {
                    falseAlarms++;
                }
            }
            result.put(type, new EvaluationReport.TypeStats(realOfType.size(), caught, falseAlarms, delay));
        }
        return new EvaluationReport(result, 0);
    }
}
