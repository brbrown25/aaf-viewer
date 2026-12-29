package com.bbrownsound.aafviewer.app;

import javafx.application.Application;

/** Starts the app. Java needs a main class that is not itself a JavaFX application. */
public final class Launcher {

  private Launcher() {}

  /** Starts the app, and opens the file named on the command line if there is one. */
  public static void main(String[] args) {
    // Lets AWT, which MacOpenFiles starts, follow the system's light or dark mode like JavaFX does.
    System.setProperty("apple.awt.application.appearance", "system");
    MacOpenFiles.listen();
    Application.launch(ViewerApp.class, args);
    // On macOS, AWT would keep the app running without a window.
    System.exit(0);
  }
}
