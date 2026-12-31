package com.bbrownsound.aafviewer.app;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.image.PixelReader;
import javafx.scene.image.WritableImage;
import javafx.stage.Stage;
import javax.imageio.ImageIO;

/** Runs test code on the JavaFX thread. */
final class Fx {

  /** Something to do that may fail. */
  @FunctionalInterface
  interface Action {
    void run() throws Exception;
  }

  private static boolean started;

  private Fx() {}

  static synchronized void start() throws InterruptedException {
    if (!started) {
      CountDownLatch ready = new CountDownLatch(1);
      Platform.startup(ready::countDown);
      ready.await();
      Platform.setImplicitExit(false);
      started = true;
    }
  }

  static void run(Action action) throws Exception {
    get(() -> {
      action.run();
      return null;
    });
  }

  static <T> T get(Callable<T> call) throws Exception {
    if (Platform.isFxApplicationThread()) {
      return call.call();
    }
    FutureTask<T> task = new FutureTask<>(call);
    Platform.runLater(task);
    try {
      return task.get(20, TimeUnit.SECONDS);
    } catch (ExecutionException e) {
      if (e.getCause() instanceof Error error) {
        throw error;
      }
      throw e;
    }
  }

  /**
   * Finds something in a window. A test must not look by itself, because the window may be changing
   * at that moment.
   */
  static Node lookup(Stage stage, String selector) {
    try {
      return get(() -> stage.getScene().lookup(selector));
    } catch (Exception e) {
      throw new AssertionError("Could not look for " + selector, e);
    }
  }

  static void waitFor(Callable<Boolean> condition) throws Exception {
    waitForValue(() -> condition.call() ? true : null);
  }

  static <T> T waitForValue(Callable<T> call) throws Exception {
    long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
    while (System.nanoTime() < end) {
      T value = get(call);
      if (value != null) {
        return value;
      }
      Thread.sleep(20);
    }
    throw new AssertionError("Nothing happened within 20 seconds");
  }

  /** Finishes the drawing pass that JavaFX would otherwise do a moment later. */
  static void settle(Stage stage) throws Exception {
    run(() -> {
      // Twice, because the first pass can add scroll bars.
      for (int i = 0; i < 2; i++) {
        stage.getScene().getRoot().applyCss();
        stage.getScene().getRoot().layout();
      }
    });
  }

  /** Saves what the window looks like, to look at after the tests. */
  static void screenshot(Stage stage, String name) throws Exception {
    // Which control has the focus depends on timing, and shows. So none has it in the image.
    Node focused = get(() -> stage.getScene().getFocusOwner());
    run(() -> stage.getScene().getRoot().requestFocus());
    settle(stage);
    WritableImage image = get(() -> stage.getScene().snapshot(null));
    if (focused != null) {
      run(focused::requestFocus);
    }
    save(image, Path.of(System.getProperty("aaf.screenshots")), name + ".png");
  }

  private static void save(WritableImage image, Path folder, String name) throws IOException {
    int width = (int) image.getWidth();
    int height = (int) image.getHeight();
    BufferedImage copy = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
    PixelReader pixels = Objects.requireNonNull(image.getPixelReader());
    for (int y = 0; y < height; y++) {
      for (int x = 0; x < width; x++) {
        copy.setRGB(x, y, pixels.getArgb(x, y));
      }
    }
    Files.createDirectories(folder);
    ImageIO.write(copy, "png", folder.resolve(name).toFile());
  }
}
