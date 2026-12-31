package com.bbrownsound.aafviewer.core.audio;

import com.bbrownsound.aafviewer.core.AafObject;
import com.bbrownsound.aafviewer.core.AafValue.StreamValue;
import java.io.IOException;
import java.io.InputStream;

/**
 * One piece of included sound. It is read in small parts, so its length does not matter. Several
 * threads may read at the same time.
 */
public final class Sound {

  private static final int PART = 1 << 20;

  private final StreamValue stream;
  private final Sounds owner;
  private final SoundHeader header;

  Sound(StreamValue stream, AafObject descriptor, Sounds owner) throws IOException {
    this.stream = stream;
    this.owner = owner;
    if (stream.size() > Integer.MAX_VALUE) {
      throw new UnplayableException("it is larger than 2 GB, which the app cannot read");
    }
    try (InputStream in = new Shared()) {
      header = SoundHeader.read(in, stream.size(), descriptor);
    }
  }

  public SoundFormat format() {
    return header.format();
  }

  /** How many samples each channel has. */
  public long frames() {
    return header.frames();
  }

  /**
   * Starts reading.
   *
   * @param from the first sample to read
   */
  public Reader read(long from) throws IOException {
    long first = Math.clamp(from, 0, frames());
    InputStream in = new Shared();
    try {
      in.skipNBytes(header.offset() + first * format().frameBytes());
      return new Reader(in, format(), frames() - first);
    } catch (IOException e) {
      in.close();
      throw e;
    }
  }

  /** Reads samples from a place in the sound to its end. */
  public static final class Reader implements AutoCloseable {

    private final InputStream in;
    private final SoundFormat format;
    private final byte[] buffer;
    private long left;

    private Reader(InputStream in, SoundFormat format, long left) {
      this.in = in;
      this.format = format;
      this.left = left;
      buffer = new byte[8192 * format.frameBytes()];
    }

    /**
     * Reads the next samples, as numbers from -1 to 1, with the channels next to each other.
     *
     * @return how many samples of each channel were read, or -1 at the end
     */
    public int read(float[] samples) throws IOException {
      int wanted = Math.min(8192, samples.length / format.channels());
      int frames = (int) Math.min(left, wanted);
      if (frames == 0) {
        return -1;
      }
      int read = in.readNBytes(buffer, 0, frames * format.frameBytes()) / format.frameBytes();
      left = read < frames ? 0 : left - read;
      for (int i = 0; i < read * format.channels(); i++) {
        samples[i] = format.sample(buffer, i * format.sampleBytes());
      }
      return read == 0 ? -1 : read;
    }

    @Override
    public void close() throws IOException {
      in.close();
    }
  }

  /** The media's bytes. The container has one place it reads from, so readers take turns. */
  private final class Shared extends InputStream {

    private final InputStream in;

    Shared() throws IOException {
      in = owner.locked(stream::open);
    }

    @Override
    public int read() throws IOException {
      byte[] one = new byte[1];
      return read(one, 0, 1) < 0 ? -1 : one[0] & 0xFF;
    }

    @Override
    public int read(byte[] data, int offset, int length) throws IOException {
      return owner.locked(() -> in.read(data, offset, Math.min(length, PART)));
    }

    @Override
    public long skip(long count) throws IOException {
      return owner.locked(() -> in.skip(Math.min(count, PART)));
    }

    @Override
    public void close() throws IOException {
      in.close();
    }
  }
}
