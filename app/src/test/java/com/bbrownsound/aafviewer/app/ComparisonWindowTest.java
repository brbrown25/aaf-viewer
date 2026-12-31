package com.bbrownsound.aafviewer.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bbrownsound.aafviewer.core.compare.Change;
import com.bbrownsound.aafviewer.core.report.ListTable;
import java.nio.file.Path;
import java.util.List;
import javafx.application.ColorScheme;
import javafx.scene.control.TableView;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ComparisonWindowTest {

  private static final Path FOLDER = Samples.MULTITRACK.getParent();

  private Stage stage;
  private MainWindow window;

  @BeforeAll
  static void startToolkit() throws Exception {
    Fx.start();
  }

  @BeforeEach
  void openWindow() throws Exception {
    Fx.run(() -> {
      stage = new Stage();
      window = new MainWindow(stage, null);
      stage.show();
    });
  }

  @AfterEach
  void closeWindow() throws Exception {
    Fx.run(() -> {
      window.closeDocument();
      stage.close();
    });
  }

  @Test
  void showsWhatChangedInBothVersions() throws Exception {
    ComparisonWindow shown = compareWith("transitions.aaf");
    assertFalse(shown.changes().all().isEmpty());
    assertEquals(shown.changes().all().size(), table(shown).getItems().size());

    Change trimmed = first(shown, Change.Kind.TRIMMED);
    Fx.run(() -> table(shown).getSelectionModel().select(trimmed));
    assertEquals(trimmed.before().getFirst().block(), shown.beforeView().selected());
    assertEquals(trimmed.after().getFirst().block(), shown.afterView().selected());
    Fx.screenshot(shown.stage(), "compare");

    // Selecting a clip on a timeline finds it in the list.
    Change added = first(shown, Change.Kind.ADDED);
    Fx.run(() ->
        shown
            .afterView()
            .goTo(added.after().getFirst().block(), added.after().getFirst().parents()));
    assertEquals(added, Fx.get(() -> table(shown).getSelectionModel().getSelectedItem()));

    Fx.run(() -> window.applyColors(ColorScheme.DARK));
    assertTrue(Fx.get(() -> shown.stage().getScene().getRoot().getStyleClass().contains("dark")));
    Fx.screenshot(shown.stage(), "compare-dark");
  }

  @Test
  void theTimelinesZoomAndScrollTogether() throws Exception {
    ComparisonWindow shown = compareWith("transitions.aaf");
    Fx.run(() -> shown.beforeView().zoom(6));
    assertEquals(secondsAtLeft(shown.beforeView()), secondsAtLeft(shown.afterView()), 0.1);
    assertEquals(scale(shown.beforeView()), scale(shown.afterView()), 1e-9);
    Fx.run(() -> shown.afterView().zoom(1.5));
    assertEquals(scale(shown.afterView()), scale(shown.beforeView()), 1e-9);
    Fx.run(() -> shown.afterView().fit());
    assertEquals(scale(shown.afterView()), scale(shown.beforeView()), 1e-9);
    assertEquals(0, secondsAtLeft(shown.beforeView()), 1e-6);
  }

  @Test
  void theSameFileHasNoChanges() throws Exception {
    ComparisonWindow shown = compareWith("multitrack.aaf");
    assertEquals("No clip or transition has changed.", shown.changes().summary());
  }

  @Test
  void swappingTurnsAdditionsIntoRemovals() throws Exception {
    ComparisonWindow shown = compareWith("transitions.aaf");
    long added = count(shown, Change.Kind.ADDED);
    long removed = count(shown, Change.Kind.REMOVED);
    Fx.run(shown::swap);
    assertEquals(removed, count(shown, Change.Kind.ADDED));
    assertEquals(added, count(shown, Change.Kind.REMOVED));
  }

  @Test
  void theListCanBeSavedForASpreadsheet() throws Exception {
    ComparisonWindow shown = compareWith("transitions.aaf");
    ListTable table = shown.changes().table();
    assertEquals(shown.changes().all().size(), table.rows().size());
    assertEquals(List.of("Change", "Track", "Clip"), table.columns().subList(0, 3));
    assertTrue(table.rows().stream().anyMatch(r -> r.get(4).startsWith("01:00:")));
  }

  @Test
  void closingTheFileClosesTheComparison() throws Exception {
    ComparisonWindow shown = compareWith("transitions.aaf");
    assertTrue(Fx.get(() -> shown.stage().isShowing()));
    Fx.run(() -> window.closeDocument());
    assertFalse(Fx.get(() -> shown.stage().isShowing()));
  }

  private ComparisonWindow compareWith(String name) throws Exception {
    Fx.run(() -> window.open(Samples.MULTITRACK));
    Fx.waitFor(() -> stage.getTitle().startsWith("multitrack"));
    Fx.run(() -> window.compareWith(FOLDER.resolve(name)));
    ComparisonWindow shown = Fx.waitForValue(() -> window.comparison());
    assertNotNull(shown);
    Fx.settle(shown.stage());
    return shown;
  }

  private static Change first(ComparisonWindow shown, Change.Kind kind) {
    return shown.changes().all().stream().filter(c -> c.kind() == kind).findFirst().orElseThrow();
  }

  private static long count(ComparisonWindow shown, Change.Kind kind) {
    return shown.changes().all().stream().filter(c -> c.kind() == kind).count();
  }

  @SuppressWarnings("unchecked")
  private static TableView<Change> table(ComparisonWindow shown) {
    return (TableView<Change>) shown.stage().getScene().lookup("#changes");
  }

  /** The time at the left edge, worked out from where a block is on the canvas. */
  private static double secondsAtLeft(TimelineView view) {
    TimelineLayout.Placed placed = view.currentLayout().blocks().getFirst();
    double left = placed.x() - (view.onCanvas(placed)[0] - 128);
    return view.currentLayout().seconds(left);
  }

  private static double scale(TimelineView view) {
    return view.currentLayout().x(1) - view.currentLayout().x(0);
  }
}
