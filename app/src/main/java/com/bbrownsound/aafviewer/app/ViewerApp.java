package com.bbrownsound.aafviewer.app;

import java.nio.file.Path;
import java.util.List;
import javafx.application.Application;
import javafx.stage.Stage;

/** The JavaFX application. */
public final class ViewerApp extends Application {

  private MainWindow window;

  @Override
  public void start(Stage stage) {
    window = new MainWindow(stage, getHostServices());
    stage.show();
    MacOpenFiles.openWith(window::open);
    List<String> files = getParameters().getUnnamed();
    if (!files.isEmpty()) {
      window.open(Path.of(files.getFirst()));
    }
  }

  @Override
  public void stop() {
    window.closeDocument();
  }
}
