package com.bbrownsound.aafviewer.core.audio;

import java.io.IOException;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;

/** How loud a sound is over time: the material of a waveform. It takes at most 64 KB. */
public final class Peaks {

  private static final int MOST = 1 << 16;

  /** Finer steps than this cannot be seen. */
  private static final int STEPS_A_SECOND = 400;

  private final long step;
  private final byte[] peaks;

  private Peaks(long step, int count) {
    this.step = step;
    peaks = new byte[count];
  }

  /**
   * Reads a whole sound. Where its data turns out to be damaged, the rest is silent.
   *
   * @param cancelled asked now and then
   * @throws CancellationException if it was cancelled
   */
  public static Peaks of(Sound sound, BooleanSupplier cancelled) {
    long frames = sound.frames();
    long step =
        Math.max(
            Math.max(1, sound.format().sampleRate() / STEPS_A_SECOND),
            Math.ceilDiv(frames, (long) MOST));
    Peaks peaks = new Peaks(step, (int) Math.ceilDiv(frames, step));
    int channels = sound.format().channels();
    float[] samples = new float[8192 * channels];
    try (Sound.Reader reader = sound.read(0)) {
      long at = 0;
      for (int read = reader.read(samples); read > 0; read = reader.read(samples)) {
        if (cancelled.getAsBoolean()) {
          throw new CancellationException();
        }
        for (int i = 0; i < read; i++) {
          int index = (int) ((at + i) / step);
          for (int c = 0; c < channels; c++) {
            int level = Math.round(Math.abs(samples[i * channels + c]) * 255);
            if (level > (peaks.peaks[index] & 0xFF)) {
              peaks.peaks[index] = (byte) level;
            }
          }
        }
        at += read;
      }
    } catch (IOException e) {
      if (cancelled.getAsBoolean()) {
        throw new CancellationException();
      }
    }
    return peaks;
  }

  /** The loudest moment between two samples, from 0 to 1. Outside the sound it is silent. */
  public double between(double from, double to) {
    long first = Math.max(0, (long) Math.floor(from / step));
    long last = Math.min(peaks.length - 1L, Math.max(first, (long) Math.ceil(to / step) - 1));
    int loudest = 0;
    for (long i = first; i <= last; i++) {
      loudest = Math.max(loudest, peaks[(int) i] & 0xFF);
    }
    return loudest / 255.0;
  }
}
