package com.bbrownsound.aafviewer.core.audio;

import java.util.Locale;

/**
 * How uncompressed sound is stored.
 *
 * @param container what the samples are wrapped in, such as WAV
 * @param sampleRate samples a second, for each channel
 * @param bits how many bits of a sample count. It is stored in as many whole bytes as that needs.
 * @param bigEndian whether the most significant byte of a sample comes first
 */
public record SoundFormat(
    String container,
    int sampleRate,
    int channels,
    int bits,
    Encoding encoding,
    boolean bigEndian) {

  /** What the number of a sample means. */
  public enum Encoding {
    SIGNED,
    /** Silence is in the middle of the range, as in WAV files with 8 bits. */
    UNSIGNED,
    FLOAT
  }

  static final int MAX_CHANNELS = 64;
  static final int MAX_RATE = 768_000;

  /** Refuses what no recorder makes, so that damaged numbers do no harm later. */
  static SoundFormat checked(
      String container, long rate, int channels, int bits, Encoding encoding, boolean bigEndian)
      throws UnplayableException {
    if (rate < 1 || rate > MAX_RATE || channels < 1 || channels > MAX_CHANNELS) {
      throw new UnplayableException("its description is damaged");
    }
    if (encoding == Encoding.FLOAT ? bits != 32 : bits < 1 || bits > 32) {
      throw new UnplayableException("the app does not read samples of " + bits + " bits");
    }
    return new SoundFormat(container, (int) rate, channels, bits, encoding, bigEndian);
  }

  int sampleBytes() {
    return (bits + 7) / 8;
  }

  /** The size of one sample of every channel. */
  public int frameBytes() {
    return sampleBytes() * channels;
  }

  /** Reads one sample as a number from -1 to 1. */
  float sample(byte[] data, int at) {
    int size = sampleBytes();
    int value = 0;
    for (int i = 0; i < size; i++) {
      int shift = bigEndian ? 24 - 8 * i : 8 * (4 - size + i);
      value |= (data[at + i] & 0xFF) << shift;
    }
    if (encoding == Encoding.FLOAT) {
      float number = Float.intBitsToFloat(value);
      return Float.isNaN(number) ? 0 : Math.clamp(number, -1f, 1f);
    }
    if (encoding == Encoding.UNSIGNED) {
      value ^= Integer.MIN_VALUE;
    }
    return value / 2147483648f;
  }

  /** The format in words, such as "WAV, 48 kHz, 24-bit, stereo". */
  public String describe() {
    String rate =
        sampleRate % 1000 == 0
            ? Integer.toString(sampleRate / 1000)
            : String.format(Locale.ROOT, "%.3f", sampleRate / 1000.0).replaceAll("0+$", "");
    String count =
        switch (channels) {
          case 1 -> "mono";
          case 2 -> "stereo";
          default -> channels + " channels";
        };
    String kind = encoding == Encoding.FLOAT ? "-bit float, " : "-bit, ";
    return container + ", " + rate + " kHz, " + bits + kind + count;
  }
}
