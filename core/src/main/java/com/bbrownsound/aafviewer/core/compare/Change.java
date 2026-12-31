package com.bbrownsound.aafviewer.core.compare;

import java.util.List;

/**
 * One difference between two versions of a sequence.
 *
 * @param before the shots in the first version: none when they were added, and several when they
 *     moved together
 * @param after the same shots in the second version
 * @param shift how many seconds later everything after this on the track starts because of it.
 *     Below zero means earlier.
 */
public record Change(Kind kind, List<Shot> before, List<Shot> after, double shift) {

  /** What happened. */
  public enum Kind {
    ADDED,
    REMOVED,
    /** The same material is at another time, or on another track. */
    MOVED,
    /** Another part of the same material is used. */
    TRIMMED,
    /** Other material is in the same place. */
    REPLACED
  }

  /** The first shot, in the second version if it is there. */
  public Shot main() {
    return after.isEmpty() ? before.getFirst() : after.getFirst();
  }
}
