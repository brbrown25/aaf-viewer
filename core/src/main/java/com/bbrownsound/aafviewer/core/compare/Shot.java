package com.bbrownsound.aafviewer.core.compare;

import com.bbrownsound.aafviewer.core.timeline.Block;
import java.util.List;

/**
 * A clip or a transition at its place in a sequence. Times are in seconds.
 *
 * @param block what it is on the timeline
 * @param parents the blocks it is inside of, such as effects, with the outermost first
 * @param track the name of the track, with the layer when the track has several
 * @param name the name of the clip or the transition, or empty when it is not known
 * @param source identifies the recording, or is empty when the file does not say
 * @param sourceStart where in the recording it starts
 * @param unit the length of one edit unit of the track
 */
public record Shot(
    Block block,
    List<Block> parents,
    String track,
    boolean transition,
    String name,
    String source,
    double start,
    double end,
    double sourceStart,
    double unit) {

  public double length() {
    return end - start;
  }

  /** The smallest difference to another shot that counts as one. */
  double tolerance(Shot other) {
    return Math.max(1e-6, Math.max(unit, other.unit) / 2);
  }

  /** Whether the two show the same stretch of their source. */
  boolean sameRange(Shot other) {
    double tolerance = tolerance(other);
    return Math.abs(length() - other.length()) < tolerance
        && (transition || Math.abs(sourceStart - other.sourceStart) < tolerance);
  }

  /** Whether the stretches of their sources have a part in common. */
  boolean overlaps(Shot other) {
    return sourceStart < other.sourceStart + other.length()
        && other.sourceStart < sourceStart + length();
  }
}
