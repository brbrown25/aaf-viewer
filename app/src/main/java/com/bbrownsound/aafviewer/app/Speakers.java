package com.bbrownsound.aafviewer.app;

import java.io.IOException;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.SourceDataLine;

/** Plays sound on the computer's own output. */
final class Speakers implements SoundOutput {

  @Override
  public Playing open(int sampleRate, int channels) throws IOException {
    AudioFormat format = new AudioFormat(sampleRate, 16, channels, true, false);
    SourceDataLine line;
    try {
      line = AudioSystem.getSourceDataLine(format);
      // A fifth of a second, so that stopping is quick.
      line.open(format, Math.max(1024, sampleRate / 5) * format.getFrameSize());
    } catch (LineUnavailableException | IllegalArgumentException | SecurityException e) {
      throw new IOException("This computer has no sound output that can play it.", e);
    }
    line.start();
    return new Playing() {
      @Override
      public void write(byte[] data, int length) {
        line.write(data, 0, length);
      }

      @Override
      public long played() {
        return line.getLongFramePosition();
      }

      @Override
      public void finish() {
        line.drain();
      }

      @Override
      public void close() {
        line.stop();
        line.flush();
        line.close();
      }
    };
  }
}
