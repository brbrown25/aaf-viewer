package com.bbrownsound.aafviewer.core.audio;

import com.bbrownsound.aafviewer.core.AafObject;
import com.bbrownsound.aafviewer.core.AafValue;
import com.bbrownsound.aafviewer.core.audio.SoundFormat.Encoding;
import com.bbrownsound.aafviewer.core.timeline.EditRate;
import com.bbrownsound.aafviewer.core.timeline.Values;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * Where the samples are in a piece of media, and how they are stored.
 *
 * @param offset the first byte of the samples
 * @param frames how many samples each channel has
 */
record SoundHeader(SoundFormat format, long offset, long frames) {

  /** Real headers are far smaller. More would only keep the app busy. */
  private static final long MAX_HEADER = 16L << 20;

  /** How much of a chunk that describes the sound is read. */
  private static final int MAX_FORMAT = 64;

  /** The labels of uncompressed sound start with this. The next byte says which kind. */
  private static final String UNCOMPRESSED = "04020201";

  private static final byte[] MXF = {0x06, 0x0e, 0x2b, 0x34, 0x02, 0x05, 0x01, 0x01};

  /**
   * Reads the header of included sound.
   *
   * @param in the media from its first byte
   * @param size how long the media is
   * @param descriptor what the file says about the media, which is all there is for bare samples
   */
  static SoundHeader read(InputStream in, long size, AafObject descriptor) throws IOException {
    Chunks chunks = new Chunks(in, size);
    byte[] start = in.readNBytes(12);
    chunks.at = start.length;
    if (start.length == 12) {
      String outer = ascii(start, 0);
      String inner = ascii(start, 8);
      if (inner.equals("WAVE") && (outer.equals("RIFF") || outer.equals("RF64"))) {
        return wave(chunks);
      }
      if (outer.equals("FORM") && (inner.equals("AIFF") || inner.equals("AIFC"))) {
        return aiff(chunks, inner);
      }
      if (Arrays.equals(start, 0, MXF.length, MXF, 0, MXF.length)) {
        throw new UnplayableException("it is wrapped as MXF, which the app does not read");
      }
    }
    if (!descriptor.isA("SoundDescriptor")) {
      throw new UnplayableException("it is not WAV, AIFF or plain samples");
    }
    SoundFormat format = described(descriptor);
    long frames = size / format.frameBytes();
    long length = Values.length(descriptor);
    if (length > 0) {
      // Avid pads its media, so what the file says about the length counts. It can be in frames.
      double seconds = rate(descriptor, "SampleRate").seconds(length);
      frames = Math.min(frames, Math.round(seconds * format.sampleRate()));
    }
    return new SoundHeader(format, 0, frames);
  }

  /** The format of bare samples, from the properties of their descriptor. */
  static SoundFormat described(AafObject descriptor) throws UnplayableException {
    boolean bigEndian = false;
    if (descriptor.value("Compression").orElse(null) instanceof AafValue.AuidValue compression) {
      String label = compression.id().toString().replace("-", "");
      boolean plain = label.contains(UNCOMPRESSED);
      if (!plain && !label.matches("0*")) {
        throw new UnplayableException("it is compressed");
      }
      // Of the uncompressed kinds, this is the one in the byte order of AIFF.
      bigEndian = label.contains(UNCOMPRESSED + "7e");
    }
    int bits = Math.clamp(Values.integer(descriptor, "QuantizationBits").orElse(0), 0, 999);
    int channels = Math.clamp(Values.integer(descriptor, "Channels").orElse(0), 0, 999);
    EditRate rate = rate(descriptor, "AudioSamplingRate");
    SoundFormat format =
        SoundFormat.checked(
            "plain samples",
            rate.numerator() / rate.denominator(),
            channels,
            bits,
            bits <= 8 ? Encoding.UNSIGNED : Encoding.SIGNED,
            bigEndian);
    long block = Values.integer(descriptor, "BlockAlign").orElse(0);
    if (block != 0 && block != format.frameBytes()) {
      throw new UnplayableException("its samples are packed in a way that the app does not read");
    }
    return format;
  }

  private static EditRate rate(AafObject descriptor, String property) {
    return descriptor.value(property).orElse(null) instanceof AafValue.RationalValue r
            && r.numerator() > 0
            && r.denominator() > 0
        ? new EditRate(r.numerator(), r.denominator())
        : new EditRate(1, 1);
  }

  private static SoundHeader wave(Chunks chunks) throws IOException {
    SoundFormat format = null;
    while (true) {
      chunks.next(ByteOrder.LITTLE_ENDIAN);
      if (chunks.name.equals("fmt ")) {
        format = waveFormat(chunks.content(16));
      } else if (chunks.name.equals("data")) {
        return chunks.samples(format, 0);
      }
      chunks.skip();
    }
  }

  private static SoundFormat waveFormat(ByteBuffer in) throws UnplayableException {
    int tag = Short.toUnsignedInt(in.getShort(0));
    int channels = Short.toUnsignedInt(in.getShort(2));
    long rate = Integer.toUnsignedLong(in.getInt(4));
    int block = Short.toUnsignedInt(in.getShort(12));
    int bits = Short.toUnsignedInt(in.getShort(14));
    if (tag == 0xFFFE && in.limit() >= 26) {
      // The real kind comes later in this longer form.
      tag = Short.toUnsignedInt(in.getShort(24));
    }
    if (tag != 1 && tag != 3) {
      throw new UnplayableException("it is compressed as " + compression(tag));
    }
    Encoding encoding = bits <= 8 ? Encoding.UNSIGNED : Encoding.SIGNED;
    SoundFormat format =
        SoundFormat.checked(
            "WAV", rate, channels, bits, tag == 3 ? Encoding.FLOAT : encoding, false);
    if (block != format.frameBytes()) {
      throw new UnplayableException("its samples are packed in a way that the app does not read");
    }
    return format;
  }

  private static String compression(int tag) {
    return switch (tag) {
      case 0x02, 0x11 -> "ADPCM";
      case 0x06 -> "A-law";
      case 0x07 -> "µ-law";
      case 0x50, 0x55 -> "MPEG audio";
      case 0xFF, 0x1610 -> "AAC";
      default -> "WAV type " + tag;
    };
  }

  private static SoundHeader aiff(Chunks chunks, String kind) throws IOException {
    SoundFormat format = null;
    while (true) {
      chunks.next(ByteOrder.BIG_ENDIAN);
      if (chunks.name.equals("COMM")) {
        format = aiffFormat(chunks.content(18), kind);
      } else if (chunks.name.equals("SSND")) {
        ByteBuffer in = chunks.content(8);
        // The offset counts from after the two numbers that this chunk starts with.
        return chunks.samples(format, 8 + Integer.toUnsignedLong(in.getInt(0)));
      }
      chunks.skip();
    }
  }

  private static SoundFormat aiffFormat(ByteBuffer in, String kind) throws UnplayableException {
    int channels = Short.toUnsignedInt(in.getShort(0));
    int bits = Short.toUnsignedInt(in.getShort(6));
    // The rate is a floating point number of ten bytes, which Java has no type for.
    int exponent = in.getShort(8) & 0x7FFF;
    double mantissa = (in.getLong(10) >>> 1) * 2.0;
    long rate = Math.round(mantissa * Math.pow(2, exponent - 16383 - 63));
    String type = "NONE";
    if (kind.equals("AIFC") && in.limit() >= 22) {
      type = ascii(in.array(), 18);
    }
    Encoding encoding =
        switch (type) {
          case "NONE", "twos", "sowt", "in24", "in32" -> Encoding.SIGNED;
          case "raw " -> Encoding.UNSIGNED;
          case "fl32", "FL32" -> Encoding.FLOAT;
          default ->
              throw new UnplayableException(
                  "it is compressed as " + type.replaceAll("[^ -~]", "?").strip());
        };
    return SoundFormat.checked("AIFF", rate, channels, bits, encoding, !type.equals("sowt"));
  }

  private static String ascii(byte[] data, int at) {
    return new String(data, at, 4, StandardCharsets.ISO_8859_1);
  }

  /** Walks over the parts of a WAV or AIFF file. */
  private static final class Chunks {

    private final InputStream in;
    private final long size;
    private long at;
    private String name = "";
    private long start;
    private long end;
    private ByteOrder order;

    Chunks(InputStream in, long size) {
      this.in = in;
      this.size = size;
    }

    void next(ByteOrder byteOrder) throws IOException {
      byte[] head = in.readNBytes(8);
      if (head.length < 8 || at > MAX_HEADER) {
        throw new UnplayableException("its header is damaged or has no sound");
      }
      at += 8;
      start = at;
      order = byteOrder;
      name = ascii(head, 0);
      end = at + Integer.toUnsignedLong(ByteBuffer.wrap(head).order(order).getInt(4));
    }

    /** Reads the start of the chunk, which must have at least so many bytes. */
    ByteBuffer content(int least) throws IOException {
      byte[] data = in.readNBytes((int) Math.min(end - at, MAX_FORMAT));
      at += data.length;
      if (data.length < least) {
        throw new UnplayableException("its header is damaged");
      }
      return ByteBuffer.wrap(data).order(order);
    }

    /** Goes to the next chunk, which starts at an even place. */
    void skip() throws IOException {
      long distance = end + (end & 1) - at;
      if (distance > MAX_HEADER) {
        throw new UnplayableException("its header is damaged or has no sound");
      }
      try {
        in.skipNBytes(distance);
      } catch (EOFException e) {
        throw new UnplayableException("its header is damaged or has no sound");
      }
      at += distance;
    }

    /** The samples in this chunk. Some writers leave the size open, so the media limits it. */
    SoundHeader samples(SoundFormat format, long offset) throws UnplayableException {
      if (format == null) {
        throw new UnplayableException("its header is damaged or has no sound");
      }
      long first = start + offset;
      long frames = Math.max(0, Math.min(end, size) - first) / format.frameBytes();
      return new SoundHeader(format, first, frames);
    }
  }
}
