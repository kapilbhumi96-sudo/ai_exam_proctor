package com.proctor.eval;

import java.util.List;

/** A recorded clip, already run through face detection, plus what really happened in it. */
public record ClipData(String name, List<TimedFaces> frames, List<GroundTruthEvent> truth) {
}
