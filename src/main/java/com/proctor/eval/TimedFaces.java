package com.proctor.eval;

import com.proctor.detection.FaceResult;

import java.util.List;

/** The faces found in one frame of a recorded clip, with the frame's time (milliseconds from clip start). */
public record TimedFaces(long timestampMillis, List<FaceResult> faces) {
}
