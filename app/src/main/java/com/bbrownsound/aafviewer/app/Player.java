package com.bbrownsound.aafviewer.app;

import com.bbrownsound.aafviewer.core.audio.ClipSound;
import com.bbrownsound.aafviewer.core.audio.Sound;
import java.io.IOException;
import java.util.Objects;
import java.util.function.Consumer;
import javafx.application.Platform;

/** Plays the part of a sound that a clip uses. Call it from the JavaFX thread. */
final class Player {

  /** Short enough to stop without a noticeable wait. */
  private static final int STEP = 1024;

  private final SoundOutput output;
  private final Consumer<String> ended;
  private Run current;

  /**
   * Makes a player that is silent.
   *
   * @param ended told on the JavaFX thread when a sound ends by itself: why it failed, or null
   */
  Player(SoundOutput output, Consumer<String> ended) {
    this.output = output;
    this.ended = ended;
  }

  void play(ClipSound sound) {
    stop();
    current = new Run(sound);
    Thread thread = new Thread(current, "aaf-viewer-player");
    thread.setDaemon(true);
    thread.start();
  }

  void stop() {
    if (current != null) {
      current.stopped = true;
      current = null;
    }
  }

  boolean isPlaying() {
    return current != null;
  }

  /** How far it is into the clip, in seconds. */
  double seconds() {
    return current == null ? 0 : current.seconds();
  }

  private void finished(Run run, String problem) {
    if (run == current) {
      current = null;
      ended.accept(problem);
    }
  }

  private final class Run implements Runnable {

    private final ClipSound clip;
    private volatile boolean stopped;
    private volatile SoundOutput.Playing playing;

    Run(ClipSound clip) {
      this.clip = clip;
    }

    double seconds() {
      SoundOutput.Playing now = playing;
      long played = now == null ? 0 : Math.clamp(now.played(), 0, clip.frames());
      return (double) played / clip.sound().format().sampleRate();
    }

    @Override
    public void run() {
      String problem = null;
      try {
        play();
      } catch (IOException | RuntimeException e) {
        problem = Objects.requireNonNullElse(e.getMessage(), e.toString());
      }
      String result = problem;
      Platform.runLater(() -> finished(this, result));
    }

    private void play() throws IOException {
      int channels = clip.sound().format().channels();
      // Two channels are left and right. More could mean anything, so they are mixed.
      int heard = channels == 2 ? 2 : 1;
      float[] samples = new float[STEP * channels];
      byte[] data = new byte[STEP * heard * 2];
      try (Sound.Reader reader = clip.sound().read(clip.start());
          SoundOutput.Playing out = output.open(clip.sound().format().sampleRate(), heard)) {
        playing = out;
        long left = clip.frames();
        while (left > 0 && !stopped) {
          int read = reader.read(samples);
          if (read <= 0) {
            break;
          }
          int frames = (int) Math.min(read, left);
          for (int i = 0; i < frames; i++) {
            for (int c = 0; c < heard; c++) {
              float value = heard == 2 ? samples[i * 2 + c] : mix(samples, i * channels, channels);
              int sample = Math.round(value * Short.MAX_VALUE);
              int at = (i * heard + c) * 2;
              data[at] = (byte) sample;
              data[at + 1] = (byte) (sample >> 8);
            }
          }
          out.write(data, frames * heard * 2);
          left -= frames;
        }
        if (!stopped) {
          out.finish();
        }
      }
    }

    private static float mix(float[] samples, int from, int channels) {
      float sum = 0;
      for (int i = 0; i < channels; i++) {
        sum += samples[from + i];
      }
      return sum / channels;
    }
  }
}
