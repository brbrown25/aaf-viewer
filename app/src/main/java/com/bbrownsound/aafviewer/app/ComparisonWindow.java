package com.bbrownsound.aafviewer.app;

import com.bbrownsound.aafviewer.core.AafObject;
import com.bbrownsound.aafviewer.core.compare.Change;
import com.bbrownsound.aafviewer.core.compare.Comparison;
import com.bbrownsound.aafviewer.core.compare.Shot;
import com.bbrownsound.aafviewer.core.report.Csv;
import com.bbrownsound.aafviewer.core.timeline.Block;
import com.bbrownsound.aafviewer.core.timeline.Clock;
import com.bbrownsound.aafviewer.core.timeline.Timeline;
import java.io.File;
import java.io.IOException;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.geometry.Orientation;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.SplitPane;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.ToolBar;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import javafx.util.StringConverter;

/** Shows two versions of a sequence, one above the other, and a list of what changed. */
final class ComparisonWindow {

  /** One of the two versions. */
  private final class Side {
    private final Document document;
    private final TimelineView view = new TimelineView(this::selected);
    private final ComboBox<AafObject> sequences = new ComboBox<>();
    private final BorderPane pane = new BorderPane(view);
    private final Label label = new Label();

    Side(Document document, AafObject shown) {
      this.document = document;
      sequences.setConverter(
          new StringConverter<>() {
            @Override
            public String toString(AafObject mob) {
              return mob == null ? "" : Display.mob(mob);
            }

            @Override
            public AafObject fromString(String text) {
              throw new UnsupportedOperationException();
            }
          });
      sequences
          .getItems()
          .setAll(
              document.mobs().mobs().stream()
                  .filter(m -> m.isA("CompositionMob") || m == shown)
                  .toList());
      sequences.setValue(shown);
      sequences.setMaxWidth(420);
      sequences.valueProperty().addListener((o, was, is) -> compare());
      label.setMinWidth(60);
      label.setLabelFor(sequences);
      HBox bar = new HBox(8, label, sequences, new Label(document.title()));
      bar.getStyleClass().add("version");
      pane.setTop(bar);
    }

    Timeline timeline() {
      return document.timeline(sequences.getValue());
    }

    void selected(AafObject object) {
      if (busy) {
        return;
      }
      table.getItems().stream()
          .filter(c ->
              (this == before ? c.before() : c.after())
                  .stream().anyMatch(s -> s.block().object() == object))
          .findFirst()
          .ifPresentOrElse(
              c -> {
                busy = true;
                table.getSelectionModel().select(c);
                table.scrollTo(c);
                busy = false;
              },
              table.getSelectionModel()::clearSelection);
    }
  }

  private final Stage stage = new Stage();
  private final BorderPane root = new BorderPane();
  private final TableView<Change> table = new TableView<>();
  private final Label summary = new Label();
  private final SplitPane panes = new SplitPane();
  private Side before;
  private Side after;
  private Changes changes;
  private boolean busy;

  /**
   * Compares the open document with another one, which is closed together with the window.
   *
   * @param shown the sequence to start with in the open document
   */
  ComparisonWindow(Document open, AafObject shown, Document other, String styles) {
    before = new Side(open, shown);
    after = new Side(other, other.main().orElseThrow());
    TimelineView.link(before.view, after.view);

    Button swap = Buttons.make("Swap", "Change which version is the earlier one", this::swap);
    Button save = Buttons.make("Save list…", "Save the changes for a spreadsheet", this::save);
    root.setTop(new ToolBar(swap, save, summary));
    table.setId("changes");
    table.setPlaceholder(new Label("Nothing to list."));
    table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
    column("Change", 90, c -> Changes.name(c.kind()));
    column("Track", 110, Changes::track);
    column("Clip", 220, Changes::clip);
    column("Before", 100, c -> changes.timeBefore(c));
    column("After", 100, c -> changes.timeAfter(c));
    column("Details", 500, Changes::describe);
    table.getSelectionModel().selectedItemProperty().addListener((o, was, is) -> goTo(is));
    panes.setOrientation(Orientation.VERTICAL);
    panes.setDividerPositions(0.36, 0.72);
    root.setCenter(panes);

    Scene scene = new Scene(root, 1200, 860);
    scene.getStylesheets().add(styles);
    stage.setScene(scene);
    stage.setTitle("Compare – AAF Viewer");
    stage.setOnHidden(e -> closeQuietly(other));
    arrange();
    compare();
  }

  private void column(String title, double width, Function<Change, String> text) {
    TableColumn<Change, String> column = new TableColumn<>(title);
    column.setCellValueFactory(c -> new ReadOnlyStringWrapper(text.apply(c.getValue())));
    column.setPrefWidth(width);
    // The list is in time order, and timecodes and words would sort in confusing ways.
    column.setSortable(false);
    table.getColumns().add(column);
  }

  void show() {
    stage.show();
  }

  void close() {
    stage.close();
  }

  Stage stage() {
    return stage;
  }

  TimelineView beforeView() {
    return before.view;
  }

  TimelineView afterView() {
    return after.view;
  }

  Changes changes() {
    return changes;
  }

  void applyColors(boolean dark, Palette palette) {
    root.getStyleClass().remove("dark");
    if (dark) {
      root.getStyleClass().add("dark");
    }
    before.view.setPalette(palette);
    after.view.setPalette(palette);
  }

  private void arrange() {
    before.label.setText("Before");
    after.label.setText("After");
    panes.getItems().setAll(before.pane, after.pane, table);
    SplitPane.setResizableWithParent(table, false);
    HBox.setHgrow(summary, Priority.ALWAYS);
  }

  void swap() {
    double[] dividers = panes.getDividerPositions();
    Side first = before;
    before = after;
    after = first;
    arrange();
    panes.setDividerPositions(dividers);
    compare();
  }

  private void compare() {
    Timeline first = before.timeline();
    Timeline second = after.timeline();
    changes =
        new Changes(
            Comparison.of(first, before.document.mobs(), second, after.document.mobs()),
            new Clock(first),
            new Clock(second));
    before.view.show(first);
    after.view.show(second);
    before.view.mark(marks(Change::before));
    after.view.mark(marks(Change::after));
    table.getItems().setAll(changes.all());
    summary.setText(changes.summary());
    before.view.fit();
  }

  private Map<Block, TimelineView.Mark> marks(Function<Change, List<Shot>> shots) {
    Map<Block, TimelineView.Mark> marks = new IdentityHashMap<>();
    for (Change change : changes.all()) {
      for (Shot shot : shots.apply(change)) {
        TimelineView.Mark mark = Changes.mark(change.kind());
        marks.put(shot.block(), mark);
        // A closed effect hides the clip inside, so it carries the mark as well.
        shot.parents().stream()
            .filter(b -> b.kind() != Block.Kind.LAYERS)
            .forEach(b -> marks.putIfAbsent(b, mark));
      }
    }
    return marks;
  }

  /** Lines the two versions up at a change and shows it in both. */
  private void goTo(Change change) {
    if (change == null || busy) {
      return;
    }
    busy = true;
    if (!change.before().isEmpty() && !change.after().isEmpty()) {
      before.view.align(change.before().getFirst().start() - change.after().getFirst().start());
    }
    goTo(before.view, change.before());
    goTo(after.view, change.after());
    busy = false;
  }

  private static void goTo(TimelineView view, List<Shot> shots) {
    if (!shots.isEmpty()) {
      view.goTo(shots.getFirst().block(), shots.getFirst().parents());
    }
  }

  private void save() {
    FileChooser chooser = new FileChooser();
    chooser.setTitle("Save the changes");
    chooser.setInitialFileName("changes.csv");
    chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("CSV files", "*.csv"));
    File file = chooser.showSaveDialog(stage);
    if (file == null) {
      return;
    }
    try {
      ListExport.save(Csv.bytes(changes.table()), file.toPath(), before.document, after.document);
    } catch (IOException e) {
      Alert alert = new Alert(Alert.AlertType.ERROR);
      alert.initOwner(stage);
      alert.setTitle("AAF Viewer");
      alert.setHeaderText("Could not save the list");
      alert.setContentText(e.getMessage());
      alert.getDialogPane().getStylesheets().setAll(stage.getScene().getStylesheets());
      if (root.getStyleClass().contains("dark")) {
        alert.getDialogPane().getStyleClass().add("dark");
      }
      alert.show();
    }
  }

  private static void closeQuietly(Document document) {
    try {
      document.close();
    } catch (IOException e) {
      // Nothing was written, so there is nothing to lose.
    }
  }
}
