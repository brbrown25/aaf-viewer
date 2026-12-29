package com.bbrownsound.aafviewer.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bbrownsound.aafviewer.app.TimelineLayout.Placed;
import com.bbrownsound.aafviewer.core.timeline.Block;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;
import javafx.application.ColorScheme;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Uses the real window, drawn in memory, the way a person would. */
class MainWindowTest {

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
  void opensTheSampleOnItsMainSequence() throws Exception {
    Fx.screenshot(stage, "welcome");
    Fx.run(() -> ((Button) find("#open-sample")).fire());
    Fx.waitFor(() -> stage.getTitle().startsWith("Sample project"));
    Fx.settle(stage);
    assertEquals("OTIO TEST - multitrack.Exported.01", text("#inspector-title"));
    assertTrue(text("#inspector-explanation").startsWith("A sequence"));
    assertFalse(find("#problems").isVisible());
    Fx.screenshot(stage, "timeline");
  }

  @Test
  void clickingSelectsAndExpandsABlock() throws Exception {
    openRealProject();
    Placed clip = placed(b -> b.kind() == Block.Kind.CLIP && b.label().equals("KOLL-HD.mp4"));
    click(clip, 22, 1);
    assertEquals(clip.block(), view().selected());
    assertEquals("KOLL-HD.mp4", text("#inspector-title"));
    double before = Fx.get(() -> view().currentLayout().height());

    click(clip, 5, 1);
    assertTrue(Fx.get(() -> view().currentLayout().height()) > before);
    Fx.screenshot(stage, "expanded-clip");
    Fx.run(() -> window.applyColors(ColorScheme.DARK));
    Fx.screenshot(stage, "dark");
    Placed tape = placed(b -> b.kind() == Block.Kind.SOURCE);
    assertTrue(tape.y() > clip.y());

    click(placed(b -> b == clip.block()), 60, 2);
    assertEquals(before, Fx.get(() -> view().currentLayout().height()));
  }

  @Test
  void expandingANarrowBlockZoomsInSoThatItCanBeRead() throws Exception {
    openRealProject();
    Placed effect = placed(b -> b.kind() == Block.Kind.EFFECT);
    Fx.run(() -> view().toggle(effect.block()));
    Placed clip = placed(b -> b.kind() == Block.Kind.CLIP && b.length() == 83);
    assertTrue(clip.width() < 20);
    Fx.run(() -> {
      view().select(clip);
      view().toggle(clip.block());
    });
    assertTrue(placed(b -> b == clip.block()).width() > 200);
    Fx.screenshot(stage, "expanded-effect");
  }

  @Test
  void theKeyboardMovesAndExpands() throws Exception {
    openRealProject();
    press(KeyCode.DOWN);
    Block first = view().selected();
    press(KeyCode.DOWN);
    press(KeyCode.DOWN);
    Block below = view().selected();
    assertNotEquals(first, below);
    press(KeyCode.RIGHT);
    Block right = view().selected();
    assertTrue(right == below || right.start() >= below.start());
    press(KeyCode.UP);
    press(KeyCode.LEFT);
    press(KeyCode.PLUS);
    press(KeyCode.MINUS);
    double before = Fx.get(() -> view().currentLayout().height());
    Fx.run(() -> view().select(firstPlaced(b -> b.kind() == Block.Kind.CLIP)));
    press(KeyCode.ENTER);
    assertTrue(Fx.get(() -> view().currentLayout().height()) > before);
  }

  @Test
  void aClipLeadsToItsSource() throws Exception {
    openRealProject();
    click(placed(b -> b.kind() == Block.Kind.CLIP && b.label().equals("KOLL-HD.mp4")), 22, 1);
    Fx.run(() -> ((Button) find("#inspector-open")).fire());
    assertEquals("Master clip · AAF class MasterMob", text("#inspector-type"));
    assertTrue(placed(b -> b.kind() == Block.Kind.CLIP).width() > 300);
  }

  @Test
  void theSelectionFollowsToTheMetadata() throws Exception {
    openRealProject();
    Placed clip = placed(b -> b.kind() == Block.Kind.CLIP);
    Fx.run(() -> {
      view().select(clip);
      tabs().getSelectionModel().select(1);
    });
    assertEquals(clip.block().object(), Fx.get(() -> metadata().selected().object()));
    Fx.screenshot(stage, "metadata");
  }

  @Test
  void searchStepsThroughMatches() throws Exception {
    openRealProject();
    Fx.run(() -> {
      tabs().getSelectionModel().select(1);
      ((TextField) metadata().lookup("#metadata-search")).setText("locator");
      metadata().findNext();
    });
    Rows.Row first = Fx.get(() -> metadata().selected());
    assertTrue(first.name().toLowerCase(Locale.ROOT).contains("locator"), first::name);
    Fx.run(() -> metadata().findNext());
    Rows.Row second = Fx.get(() -> metadata().selected());
    assertNotEquals(first, second);
    assertTrue(second.name().toLowerCase(Locale.ROOT).contains("locator"), second::name);
  }

  @Test
  void everyMobOfEverySampleCanBeDrawn() throws Exception {
    for (Path sample : Samples.healthy()) {
      try (Document document = Document.open(sample, "sample")) {
        for (var mob : document.mobs().mobs()) {
          Fx.run(() -> {
            TimelineView view = new TimelineView(o -> {});
            view.resize(900, 500);
            view.layout();
            view.show(document.timeline(mob));
            for (Placed p : List.copyOf(view.currentLayout().blocks())) {
              view.toggle(p.block());
            }
            assertTrue(view.currentLayout().height() >= 0);
          });
        }
      }
    }
  }

  @Test
  void aFileThatIsNotAnAafGivesAMessage(@TempDir Path folder) throws Exception {
    Path wrong = Files.writeString(folder.resolve("notes.aaf"), "not an AAF");
    Fx.run(() -> window.open(wrong));
    Label message =
        Fx.waitForValue(() ->
            Stage.getWindows().stream()
                .map(w -> w.getScene().getRoot().lookup(".dialog-pane .content.label"))
                .filter(Label.class::isInstance)
                .map(Label.class::cast)
                .findFirst()
                .orElse(null));
    assertTrue(message.getText().contains("notes.aaf is not an AAF file"), message.getText());
    assertInstanceOf(Button.class, find("#open-sample"));
    Fx.run(() -> message.getScene().getWindow().hide());
  }

  @Test
  void closingReturnsToTheStart() throws Exception {
    openRealProject();
    Fx.run(() -> window.closeDocument());
    assertInstanceOf(Button.class, find("#open-sample"));
    assertNull(find("#timeline-canvas"));
  }

  private void openRealProject() throws Exception {
    Fx.run(() -> window.open(Samples.MULTITRACK));
    Fx.waitFor(() -> stage.getTitle().startsWith("multitrack"));
    Fx.settle(stage);
  }

  private Node find(String id) throws Exception {
    return Fx.get(() -> stage.getScene().lookup(id));
  }

  private String text(String id) throws Exception {
    return ((Label) find(id)).getText();
  }

  private TabPane tabs() {
    return (TabPane) stage.getScene().lookup(".tab-pane");
  }

  private TimelineView view() {
    return (TimelineView) tabs().getTabs().get(0).getContent();
  }

  private MetadataView metadata() {
    return (MetadataView) tabs().getTabs().get(1).getContent();
  }

  private Placed firstPlaced(Predicate<Block> wanted) {
    return view().currentLayout().blocks().stream()
        .filter(p -> wanted.test(p.block()))
        .findFirst()
        .orElseThrow();
  }

  private Placed placed(Predicate<Block> wanted) throws Exception {
    return Fx.get(() -> firstPlaced(wanted));
  }

  private void click(Placed placed, double inBar, int count) throws Exception {
    Fx.run(() -> {
      Node canvas = view().lookup("#timeline-canvas");
      double[] at = view().onCanvas(placed);
      Point2D point = canvas.localToScene(at[0] + inBar, at[1] + 10);
      double x = point.getX();
      double y = point.getY();
      canvas.fireEvent(
          new MouseEvent(
              MouseEvent.MOUSE_PRESSED,
              x,
              y,
              x,
              y,
              MouseButton.PRIMARY,
              count,
              false,
              false,
              false,
              false,
              true,
              false,
              false,
              true,
              false,
              true,
              null));
    });
  }

  private void press(KeyCode code) throws Exception {
    Fx.run(() ->
        view()
            .lookup("#timeline-canvas")
            .fireEvent(
                new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, false, false, false)));
  }
}
