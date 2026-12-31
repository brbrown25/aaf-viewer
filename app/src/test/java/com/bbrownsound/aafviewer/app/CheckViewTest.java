package com.bbrownsound.aafviewer.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bbrownsound.aafviewer.core.check.Finding;
import com.bbrownsound.aafviewer.core.check.Finding.Place;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import javafx.application.ColorScheme;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TabPane;
import javafx.scene.control.TreeItem;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Uses the check in the real window, drawn in memory. */
class CheckViewTest {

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
      window.open(Samples.MULTITRACK);
    });
    Fx.waitFor(() -> stage.getTitle().startsWith("multitrack"));
    Fx.settle(stage);
  }

  @AfterEach
  void closeWindow() throws Exception {
    Fx.run(() -> {
      window.closeDocument();
      stage.close();
    });
  }

  @Test
  void runsWhenItIsFirstShown() throws Exception {
    assertNull(Fx.get(() -> view().tree().getRoot()));
    showCheck();
    List<String> groups =
        Fx.get(() ->
            view().tree().getRoot().getChildren().stream()
                .map(i -> i.getValue().toString())
                .toList());
    assertEquals(
        List.of(
            "The file itself – Nothing found by these checks",
            "Handing it over – 1 warning, 2 notes",
            "What was checked",
            "What was not checked"),
        groups);
    TreeItem<Object> media = finding("Media that is not included");
    Fx.run(() -> {
      media.setExpanded(true);
      view().tree().getSelectionModel().select(media);
    });
    assertTrue(text("#check-explanation").startsWith("The receiver needs these files"));
    assertTrue(Fx.get(() -> find("#check-timeline").isDisabled()));
    Fx.screenshot(stage, "check");
    Fx.run(() -> window.applyColors(ColorScheme.DARK));
    Fx.screenshot(stage, "check-dark");
  }

  @Test
  void aFindingLeadsToTheTimelineAndTheMetadata() throws Exception {
    showCheck();
    TreeItem<Object> clip =
        finding("Clips with handles shorter than 1 second").getChildren().get(0);
    var object = ((Place) clip.getValue()).object();
    select(clip);
    assertEquals("tech.fux (loop)-HD.mp4", text("#inspector-title"));
    Fx.run(() -> ((Button) find("#check-timeline")).fire());
    assertEquals(0, tabs().getSelectionModel().getSelectedIndex());
    assertEquals("AAF class SourceClip", text("#inspector-type"));

    showCheck();
    select(null);
    select(clip);
    Fx.run(() -> ((Button) find("#check-metadata")).fire());
    assertEquals(2, tabs().getSelectionModel().getSelectedIndex());
    MetadataView metadata = (MetadataView) tabs().getTabs().get(2).getContent();
    assertEquals(object, Fx.get(() -> metadata.selected().object()));
  }

  /** A clip inside a closed effect has no block of its own. */
  @Test
  void somethingHiddenLeadsToTheBlockThatHoldsIt() throws Exception {
    showCheck();
    List<TreeItem<Object>> clips =
        finding("Clips with handles shorter than 1 second").getChildren();
    TreeItem<Object> hidden =
        clips.stream()
            .filter(i -> ((Place) i.getValue()).object().parent().parent().isA("OperationGroup"))
            .findFirst()
            .orElseThrow();
    select(hidden);
    Fx.run(() -> ((Button) find("#check-timeline")).fire());
    assertEquals("AAF class OperationGroup", text("#inspector-type"));
  }

  @Test
  void savesTheReport(@TempDir Path folder) throws Exception {
    Path report = folder.resolve("report.html");
    Fx.run(() -> window.exportReport(report));
    String page = Files.readString(report);
    assertTrue(page.contains("<h1>Check of multitrack.aaf</h1>"));
    assertTrue(page.contains("Media that is not included"));

    Fx.run(() -> window.exportReport(folder.resolve("no such folder/report.html")));
    Label message =
        Fx.waitForValue(() ->
            Stage.getWindows().stream()
                .map(w -> w.getScene().getRoot().lookup(".dialog-pane .header-panel .label"))
                .filter(Label.class::isInstance)
                .map(Label.class::cast)
                .findFirst()
                .orElse(null));
    assertEquals("Could not save the report", message.getText());
    Fx.run(() -> message.getScene().getWindow().hide());
  }

  private void showCheck() throws Exception {
    Fx.run(() -> tabs().getSelectionModel().select(4));
    Fx.settle(stage);
  }

  private void select(TreeItem<Object> item) throws Exception {
    Fx.run(() -> {
      if (item == null) {
        view().tree().getSelectionModel().clearSelection();
      } else {
        item.getParent().setExpanded(true);
        view().tree().getSelectionModel().select(item);
      }
    });
  }

  private TreeItem<Object> finding(String title) throws Exception {
    return Fx.get(() ->
        view().tree().getRoot().getChildren().stream()
            .flatMap(g -> g.getChildren().stream())
            .filter(i -> i.getValue() instanceof Finding f && f.title().equals(title))
            .findFirst()
            .orElseThrow());
  }

  private TabPane tabs() {
    return (TabPane) stage.getScene().lookup(".tab-pane");
  }

  private CheckView view() {
    return (CheckView) tabs().getTabs().get(4).getContent();
  }

  private Node find(String id) {
    return stage.getScene().getRoot().lookup(id);
  }

  private String text(String id) throws Exception {
    return Fx.get(() -> ((Label) find(id)).getText());
  }
}
