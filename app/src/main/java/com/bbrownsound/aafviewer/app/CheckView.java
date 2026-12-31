package com.bbrownsound.aafviewer.app;

import com.bbrownsound.aafviewer.core.AafObject;
import com.bbrownsound.aafviewer.core.check.Check;
import com.bbrownsound.aafviewer.core.check.Finding;
import com.bbrownsound.aafviewer.core.check.Finding.Area;
import com.bbrownsound.aafviewer.core.check.Finding.Place;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Separator;
import javafx.scene.control.ToolBar;
import javafx.scene.control.Tooltip;
import javafx.scene.control.TreeCell;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import javafx.scene.layout.BorderPane;

/** What the checks found, in two groups: about the file itself, and about handing it over. */
final class CheckView extends BorderPane {

  private static final String EXPLANATION =
      "Select a finding to see why it matters, or a line below it to see the object.";

  private final TreeView<Object> tree = new TreeView<>();
  private final Label status = new Label();
  private final Button timeline;
  private final Button metadata;
  private Check check;

  /**
   * Makes an empty view.
   *
   * @param onSelect takes the object of a line that is selected
   * @param onTimeline shows an object on its timeline
   * @param onMetadata shows an object in the metadata
   */
  CheckView(
      Consumer<AafObject> onSelect,
      Consumer<AafObject> onTimeline,
      Consumer<AafObject> onMetadata,
      Runnable onExport) {
    timeline =
        Buttons.make(
            "Show on timeline",
            "Go to the selected object on the timeline",
            () -> onTimeline.accept(selected()));
    timeline.setId("check-timeline");
    metadata =
        Buttons.make(
            "Show in metadata",
            "Go to the selected object in the metadata",
            () -> onMetadata.accept(selected()));
    metadata.setId("check-metadata");
    setTop(
        new ToolBar(
            timeline,
            metadata,
            new Separator(),
            Buttons.make(
                "Export report…", "Save every finding as a page to print or send", onExport)));

    tree.setId("check-findings");
    tree.setShowRoot(false);
    tree.setCellFactory(t -> new Cell());
    tree.getSelectionModel()
        .selectedItemProperty()
        .addListener((o, was, is) -> {
          explain(is == null ? null : is.getValue());
          if (selected() != null) {
            onSelect.accept(selected());
          }
        });
    setCenter(tree);
    status.setId("check-explanation");
    status.getStyleClass().add("status");
    status.setWrapText(true);
    status.setMinHeight(USE_PREF_SIZE);
    status.setMaxWidth(Double.MAX_VALUE);
    setBottom(status);
    explain(null);
  }

  /** Shows findings, or nothing when there is no file. */
  void show(Check newCheck) {
    if (newCheck == check) {
      return;
    }
    check = newCheck;
    if (check == null) {
      tree.setRoot(null);
      return;
    }
    TreeItem<Object> root = new TreeItem<>();
    for (Area area : Area.values()) {
      TreeItem<Object> group = item(area.title() + " – " + check.summary(area));
      group.setExpanded(true);
      for (Finding finding : check.findings(area)) {
        TreeItem<Object> found = item(finding);
        finding.places().forEach(p -> found.getChildren().add(item(p)));
        group.getChildren().add(found);
      }
      root.getChildren().add(group);
    }
    root.getChildren().add(list("What was checked", checked()));
    root.getChildren().add(list("What was not checked", Check.notChecked()));
    tree.setRoot(root);
  }

  private static List<String> checked() {
    return Stream.of(Area.values()).flatMap(a -> Check.checked(a).stream()).toList();
  }

  private static TreeItem<Object> list(String title, List<String> lines) {
    TreeItem<Object> group = item(title);
    lines.forEach(l -> group.getChildren().add(item(l)));
    return group;
  }

  private static TreeItem<Object> item(Object value) {
    return new TreeItem<>(value);
  }

  TreeView<Object> tree() {
    return tree;
  }

  /** The object of the selected line, or null. */
  private AafObject selected() {
    TreeItem<Object> item = tree.getSelectionModel().getSelectedItem();
    return item != null && item.getValue() instanceof Place place ? place.object() : null;
  }

  private void explain(Object value) {
    boolean none = selected() == null;
    metadata.setDisable(none);
    timeline.setDisable(none || mobOf(selected()) == null);
    status.setText(
        switch (value) {
          case Finding f -> f.why();
          case Place p -> findingOf(p).why();
          case null, default -> EXPLANATION;
        });
  }

  /** The title of the finding that is selected, itself or one of its places, or empty. */
  String selectedFinding() {
    TreeItem<Object> item = tree.getSelectionModel().getSelectedItem();
    return switch (item == null ? null : item.getValue()) {
      case Finding f -> f.title();
      case Place p -> findingOf(p).title();
      case null, default -> "";
    };
  }

  private Finding findingOf(Place place) {
    return check.findings().stream()
        .filter(f -> f.places().stream().anyMatch(p -> p == place))
        .findFirst()
        .orElseThrow();
  }

  /** The mob an object is in, if it has tracks to show. */
  static AafObject mobOf(AafObject object) {
    AafObject o = object;
    while (o != null && !o.isA("Mob")) {
      o = o.parent();
    }
    return o == null || o.children("Slots").isEmpty() ? null : o;
  }

  /** A line of the tree. The severity is a word as well as a colour. */
  private static final class Cell extends TreeCell<Object> {

    @Override
    protected void updateItem(Object item, boolean empty) {
      super.updateItem(item, empty);
      setGraphic(null);
      setTooltip(null);
      if (empty || item == null) {
        setText(null);
      } else if (item instanceof Finding f) {
        Label severity = new Label(f.severity().title());
        severity
            .getStyleClass()
            .addAll("severity", "severity-" + f.severity().name().toLowerCase(Locale.ROOT));
        setGraphic(severity);
        setText("%s (%,d)".formatted(f.title(), f.places().size()));
      } else {
        String text = item instanceof Place p ? p.text() : item.toString();
        setText(text.lines().collect(Collectors.joining(" ")));
        setTooltip(new Tooltip(text));
      }
    }
  }
}
