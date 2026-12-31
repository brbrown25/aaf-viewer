package com.bbrownsound.aafviewer.app;

import java.util.List;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuBar;
import javafx.scene.control.MenuItem;
import javafx.scene.input.KeyCombination;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

/** The list of keyboard shortcuts. Those of the menus come from the menus themselves. */
final class Shortcuts {

  private static final String ARROWS = "← → ↑ ↓";

  private Shortcuts() {}

  static Node list(MenuBar bar) {
    VBox left =
        new VBox(
            18,
            section(
                "On the timeline",
                List.of(
                    row("P", "Play or stop the selected clip"),
                    row(ARROWS, "Move between blocks"),
                    row("Enter or Space", "Open or close a block"),
                    row(key("Shift+Up") + "  " + key("Shift+Down"), "Move between tracks"),
                    row(key("Shift+Left") + "  " + key("Shift+Right"), "Fold or open a track"),
                    row("+  −", "Zoom in or out"))),
            section(
                "In a diagram",
                List.of(
                    row(ARROWS, "Move between boxes"),
                    row("Enter or Space", "Open or close a box"),
                    row("+  −", "Zoom in or out"))));
    VBox right = new VBox(18);
    for (Menu menu : bar.getMenus()) {
      List<Label[]> rows =
          menu.getItems().stream()
              .filter(i -> i.getAccelerator() != null)
              .map(Shortcuts::row)
              .toList();
      if (!rows.isEmpty()) {
        right.getChildren().add(section(menu.getText() + " menu", rows));
      }
    }
    HBox columns = new HBox(40, left, right);
    columns.setId("shortcuts");
    return columns;
  }

  private static Label[] row(MenuItem item) {
    return row(item.getAccelerator().getDisplayText(), item.getText().replace("…", ""));
  }

  private static Label[] row(String keys, String action) {
    Label label = new Label(keys);
    label.getStyleClass().add("keys");
    label.setMinWidth(Label.USE_PREF_SIZE);
    return new Label[] {label, new Label(action)};
  }

  /** The keys as this computer writes them. */
  private static String key(String combination) {
    return KeyCombination.valueOf(combination).getDisplayText();
  }

  private static Node section(String title, List<Label[]> rows) {
    GridPane grid = new GridPane(16, 6);
    for (int i = 0; i < rows.size(); i++) {
      grid.addRow(i, rows.get(i));
    }
    Label heading = new Label(title);
    heading.getStyleClass().add("heading");
    return new VBox(8, heading, grid);
  }
}
