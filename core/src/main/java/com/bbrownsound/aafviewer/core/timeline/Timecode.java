package com.bbrownsound.aafviewer.core.timeline;

import com.bbrownsound.aafviewer.core.AafObject;
import com.bbrownsound.aafviewer.core.AafValue;

/**
 * A timecode address, such as 16:22:50:13.
 *
 * @param frame the frame number, counted from 00:00:00:00
 * @param fps the whole number of frames in a second of timecode
 * @param drop whether numbers are skipped to keep 29.97 fps in step with the clock
 */
public record Timecode(long frame, int fps, boolean drop) {

  /** Reads a Timecode object, or returns null when it does not say how fast it counts. */
  static Timecode of(AafObject timecode) {
    int fps = (int) Values.integer(timecode, "FPS").orElse(0);
    boolean drop =
        timecode.value("Drop").orElse(null) instanceof AafValue.EnumValue e && e.isTrue();
    return fps <= 0 ? null : new Timecode(Values.integer(timecode, "Start").orElse(0), fps, drop);
  }

  public Timecode plus(long frames) {
    return new Timecode(frame + frames, fps, drop);
  }

  @Override
  public String toString() {
    long day = 24L * 3600 * fps;
    long number = Math.abs(frame);
    if (drop && fps % 30 == 0) {
      // 2 numbers (4 at 60 fps) are skipped each minute, except every tenth minute.
      long skipped = fps / 15;
      long perMinute = 60L * fps - skipped;
      long perTenMinutes = 600L * fps - 9 * skipped;
      long tens = number / perTenMinutes;
      long rest = number % perTenMinutes;
      long minutes = rest < 60L * fps ? 0 : 1 + (rest - 60L * fps) / perMinute;
      number += tens * 9 * skipped + minutes * skipped;
    }
    number %= day;
    long seconds = number / fps;
    return "%s%02d:%02d:%02d%s%02d"
        .formatted(
            frame < 0 ? "-" : "",
            seconds / 3600,
            seconds / 60 % 60,
            seconds % 60,
            drop ? ";" : ":",
            number % fps);
  }
}
