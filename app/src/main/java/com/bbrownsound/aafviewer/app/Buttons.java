package com.bbrownsound.aafviewer.app;

import javafx.scene.control.Button;
import javafx.scene.control.Tooltip;

/** Makes the buttons of the tool bars. */
final class Buttons {

  private Buttons() {}

  static Button make(String text, String hint, Runnable action) {
    Button button = new Button(text);
    button.setTooltip(new Tooltip(hint));
    button.setAccessibleText(hint);
    button.setOnAction(e -> action.run());
    return button;
  }
}
