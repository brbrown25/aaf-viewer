package com.bbrownsound.aafviewer.core.timeline;

/** Writes times as the sequence's own timecode, or as hours, minutes and seconds without one. */
public final class Clock {

  private final Timecode start;
  private final EditRate rate;

  public Clock(Timeline timeline) {
    start = timeline.startTimecode();
    rate =
        timeline.tracks().stream()
            .filter(t -> t.kind() == Track.Kind.TIMECODE)
            .map(Track::editRate)
            .findFirst()
            .orElse(null);
  }

  /** The time that a timeline shows at a moment. */
  public String at(double seconds) {
    return start == null || rate == null
        ? plain(seconds)
        : start.plus(rate.units(seconds)).toString();
  }

  /**
   * How long it is between two moments, in the frames that lie between the times shown for them.
   */
  public String between(double from, double to) {
    return start == null || rate == null
        ? plain(to - from)
        : new Timecode(rate.units(to) - rate.units(from), start.fps(), start.drop()).toString();
  }

  private static String plain(double seconds) {
    long hundredths = Math.round(Math.abs(seconds) * 100);
    return "%s%d:%02d:%02d.%02d"
        .formatted(
            seconds < 0 && hundredths > 0 ? "-" : "",
            hundredths / 360_000,
            hundredths / 6000 % 60,
            hundredths / 100 % 60,
            hundredths % 100);
  }
}
