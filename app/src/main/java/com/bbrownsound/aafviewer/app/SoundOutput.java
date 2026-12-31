package com.bbrownsound.aafviewer.app;

import java.io.IOException;

/** Where sound is played. Tests use one that is silent. */
@FunctionalInterface
interface SoundOutput {

  /**
   * Gets ready to play samples of 16 bits, with the least significant byte first.
   *
   * @throws IOException if this computer cannot play it. The message is for the person using it.
   */
  Playing open(int sampleRate, int channels) throws IOException;

  /** Something that is being played. One thread writes, and any thread may ask how far it is. */
  interface Playing extends AutoCloseable {

    /** Plays more, and waits when it is too far ahead. */
    void write(byte[] data, int length);

    /** How many samples of each channel were heard so far. */
    long played();

    /** Waits until everything was heard. */
    void finish();

    /** Falls silent at once. */
    @Override
    void close();
  }
}
