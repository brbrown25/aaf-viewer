package com.bbrownsound.aafviewer.core.timeline;

import com.bbrownsound.aafviewer.core.AafObject;

/**
 * One track of a mob. AAF calls it a mob slot.
 *
 * @param origin the edit unit that lines up with zero on the other tracks
 */
public record Track(
    AafObject slot, String name, Kind kind, EditRate editRate, long origin, Lane lane) {

  /** What a track carries, in the order tracks are shown. */
  public enum Kind {
    MARKER,
    TIMECODE,
    PICTURE,
    SOUND,
    OTHER
  }

  /** The time of an edit unit, on the clock that all tracks of the mob share. */
  public double seconds(long units) {
    return editRate.seconds(units - origin);
  }

  public double endSeconds() {
    return seconds(lane.end());
  }
}
