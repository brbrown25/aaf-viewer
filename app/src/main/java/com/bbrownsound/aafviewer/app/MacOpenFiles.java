package com.bbrownsound.aafviewer.app;

import java.awt.Desktop;
import java.net.URI;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import javafx.application.Platform;

/**
 * Receives the files that a person opens from the Finder. macOS sends these as events, where other
 * systems put them on the command line.
 *
 * <p>The event for the file that starts the app comes very early. AWT has to be listening before
 * JavaFX starts to receive it, and the file is kept until there is a window to show it.
 */
final class MacOpenFiles {

  private static Path waiting;
  private static Consumer<Path> opener;

  private MacOpenFiles() {}

  /** Starts listening. Call this before JavaFX starts. */
  static void listen() {
    if (!System.getProperty("os.name").startsWith("Mac") || !Desktop.isDesktopSupported()) {
      return;
    }
    Desktop desktop = Desktop.getDesktop();
    if (desktop.isSupported(Desktop.Action.APP_OPEN_FILE)) {
      desktop.setOpenFileHandler(
          e -> received(e.getFiles().stream().map(f -> f.toPath().toUri()).toList()));
    }
    if (desktop.isSupported(Desktop.Action.APP_OPEN_URI)) {
      // JavaFX passes events on in this form once it is running.
      desktop.setOpenURIHandler(e -> received(List.of(e.getURI())));
    }
  }

  /** Says what to do with files, including one that came before now. It runs in JavaFX's thread. */
  static synchronized void openWith(Consumer<Path> open) {
    opener = open;
    if (waiting != null) {
      pass(waiting);
      waiting = null;
    }
  }

  static synchronized void received(List<URI> addresses) {
    Path file =
        addresses.stream()
            .filter(a -> "file".equals(a.getScheme()) && a.getPath() != null)
            .filter(a -> a.getPath().toLowerCase(Locale.ROOT).endsWith(".aaf"))
            .map(Path::of)
            .findFirst()
            .orElse(null);
    if (file != null && opener != null) {
      pass(file);
    } else if (file != null) {
      waiting = file;
    }
  }

  private static void pass(Path file) {
    Consumer<Path> open = opener;
    Platform.runLater(() -> open.accept(file));
  }
}
