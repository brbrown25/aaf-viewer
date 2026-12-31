package com.bbrownsound.aafviewer.app;

import com.bbrownsound.aafviewer.core.audio.Peaks;
import com.bbrownsound.aafviewer.core.audio.Sound;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;

/**
 * The waveforms of one open file. They are read in the background, when they are first drawn. Call
 * it from the JavaFX thread.
 */
final class Waveforms implements AutoCloseable {

  /** Each takes at most 64 KB, so together they stay below 32 MB. */
  private static final int MOST = 500;

  private static final class Entry {
    private Peaks peaks;
  }

  private final Runnable redraw;
  private final Map<Sound, Entry> entries = new LinkedHashMap<>(16, 0.75f, true);
  private final ThreadPoolExecutor reader;
  private volatile boolean closed;

  /** What was drawn since everything was last drawn again. */
  private final Set<Sound> inView = new HashSet<>();

  /**
   * Makes an empty store.
   *
   * @param redraw called when another waveform is ready
   */
  Waveforms(Runnable redraw) {
    this.redraw = redraw;
    reader =
        new ThreadPoolExecutor(
            1,
            1,
            1,
            TimeUnit.SECONDS,
            new LinkedBlockingQueue<>(),
            task -> {
              Thread thread = new Thread(task, "aaf-viewer-waveforms");
              thread.setDaemon(true);
              return thread;
            });
    reader.allowCoreThreadTimeOut(true);
  }

  /** Says that everything is about to be drawn again. */
  void startDrawing() {
    inView.clear();
  }

  /** The waveform of a sound, or null while it is being read. */
  Peaks of(Sound sound) {
    Entry entry = entries.get(sound);
    if (entry == null && !closed && makeRoom()) {
      entry = new Entry();
      entries.put(sound, entry);
      read(sound, entry);
    }
    if (entry == null) {
      return null;
    }
    inView.add(sound);
    return entry.peaks;
  }

  /** Forgets the one that was drawn longest ago, unless all of them are in view. */
  private boolean makeRoom() {
    if (entries.size() < MOST) {
      return true;
    }
    var oldest = entries.entrySet().iterator();
    if (inView.contains(oldest.next().getKey())) {
      return false;
    }
    oldest.remove();
    return true;
  }

  private void read(Sound sound, Entry entry) {
    reader.execute(() -> {
      Peaks peaks = Peaks.of(sound, () -> closed);
      Platform.runLater(() -> {
        if (!closed) {
          entry.peaks = peaks;
          redraw.run();
        }
      });
    });
  }

  @Override
  public void close() {
    closed = true;
    entries.clear();
    inView.clear();
    reader.shutdownNow();
  }
}
