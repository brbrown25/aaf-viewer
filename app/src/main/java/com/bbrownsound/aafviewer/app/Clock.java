package com.bbrownsound.aafviewer.app;

import com.bbrownsound.aafviewer.core.timeline.EditRate;
import com.bbrownsound.aafviewer.core.timeline.Timecode;
import com.bbrownsound.aafviewer.core.timeline.Timeline;
import com.bbrownsound.aafviewer.core.timeline.Track;

/** Writes times as the sequence's own timecode, or as hours, minutes and seconds without one. */
final class Clock {

  private final Timecode start;
  private final EditRate rate;

  Clock(Timeline timeline) {
    start = timeline.startTimecode();
    rate =
        timeline.tracks().stream()
            .filter(t -> t.kind() == Track.Kind.TIMECODE)
            .map(Track::editRate)
            .findFirst()
            .orElse(null);
  }

  String at(double seconds) {
    return start == null || rate == null
        ? plain(seconds)
        : start.plus(rate.units(seconds)).toString();
  }

  static String plain(double seconds) {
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
