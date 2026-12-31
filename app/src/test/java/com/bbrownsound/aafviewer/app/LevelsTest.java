package com.bbrownsound.aafviewer.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bbrownsound.aafviewer.app.TimelineLayout.Placed;
import com.bbrownsound.aafviewer.core.timeline.Block;
import com.bbrownsound.aafviewer.core.timeline.Curve;
import java.nio.file.Path;
import java.util.function.Predicate;
import javafx.application.ColorScheme;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.TabPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.image.WritableImage;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Volume, pan and fades on the timeline of the real window. */
class LevelsTest {

  private static final Path TRANSITIONS =
      Path.of(System.getProperty("aaf.samples"), "opentimelineio/transitions.aaf");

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
      window.open(TRANSITIONS);
    });
    Fx.waitFor(() -> stage.getTitle().startsWith("transitions"));
    Fx.settle(stage);
    // The pan covers the whole track, and the fades are inside it.
    Placed pan = placed(b -> has(b, Curve.Kind.PAN));
    Fx.run(() -> view().toggle(pan.block()));
  }

  @AfterEach
  void closeWindow() throws Exception {
    Fx.run(() -> {
      window.closeDocument();
      stage.close();
    });
  }

  @Test
  void clickingALineSelectsItsSetting() throws Exception {
    Placed pan = placed(b -> has(b, Curve.Kind.PAN));
    Curve curve = pan.block().curves().getFirst();
    // Between two points of a pan that stays in the centre, which is half way up.
    double between = (69 + 116) / 2.0;
    click(pan, x(pan, between), 14, 1);
    assertTrue(curve.source().isA("VaryingValue"));
    assertEquals("AAF class VaryingValue", text("#inspector-type"));
    assertTrue(status().startsWith("Pan centre  |  Effect: Audio Pan"), this::status);
    assertEquals(pan.block(), view().selected());
    Fx.screenshot(stage, "levels");
    Fx.run(() -> window.applyColors(ColorScheme.DARK));
    Fx.screenshot(stage, "levels-dark");
  }

  @Test
  void clickingAPointSelectsIt() throws Exception {
    Placed pan = placed(b -> has(b, Curve.Kind.PAN));
    double at = pan.block().curves().getFirst().points().getLast().at();
    click(pan, x(pan, at) - 1, 14, 1);
    assertEquals("AAF class ControlPoint", text("#inspector-type"));

    // The rest of the bar still selects the block, and a double-click still closes it.
    double height = Fx.get(() -> view().currentLayout().height());
    click(pan, 150, 2, 1);
    assertEquals("AAF class OperationGroup", text("#inspector-type"));
    click(pan, 150, 14, 2);
    assertTrue(Fx.get(() -> view().currentLayout().height()) < height);
  }

  @Test
  void aFadeIsSelectedOnItsSlope() throws Exception {
    Placed fade = placed(b -> has(b, Curve.Kind.FADE_OUT) && b.length() == 24);
    Levels.Hit hit =
        Levels.at(view().currentLayout(), fade, fade.x() + fade.width() / 2, fade.y() + 14);
    assertEquals("Fade out 50%", hit.text());
    assertNull(Levels.at(view().currentLayout(), fade, fade.x() + 1, fade.y() + 21));
    assertEquals(
        "Fade out 50%", Levels.describe(view().currentLayout(), fade, fade.x() + fade.width() / 2));
  }

  @Test
  void theButtonHidesTheLevels() throws Exception {
    Placed pan = placed(b -> has(b, Curve.Kind.PAN));
    WritableImage with = picture();
    ToggleButton button = Fx.get(() -> (ToggleButton) stage.getScene().lookup("#levels"));
    Fx.run(button::fire);
    assertFalse(same(with, picture()));
    click(pan, 150, 14, 1);
    assertEquals("AAF class OperationGroup", text("#inspector-type"));
  }

  @Test
  void narrowBlocksHaveNoLevels() throws Exception {
    Placed pan = placed(b -> has(b, Curve.Kind.PAN));
    Placed narrow = new Placed(pan.block(), pan.track(), pan.x(), pan.y(), 10, pan.detailsY(), 0);
    assertFalse(Levels.canShow(narrow));
    assertEquals("", Levels.describe(view().currentLayout(), narrow, pan.x()));
    assertNull(Levels.at(view().currentLayout(), narrow, pan.x(), pan.y() + 14));
  }

  private static boolean has(Block block, Curve.Kind kind) {
    return block.curves().stream().anyMatch(c -> c.kind() == kind);
  }

  private TimelineView view() {
    return (TimelineView)
        ((TabPane) stage.getScene().lookup(".tab-pane")).getTabs().getFirst().getContent();
  }

  private String status() {
    return ((Label) view().getBottom()).getText();
  }

  private String text(String id) throws Exception {
    return Fx.get(() -> ((Label) stage.getScene().lookup(id)).getText());
  }

  private Placed placed(Predicate<Block> wanted) throws Exception {
    return Fx.get(() ->
        view().currentLayout().blocks().stream()
            .filter(p -> wanted.test(p.block()))
            .findFirst()
            .orElseThrow());
  }

  /** Where an edit unit is, from the left of a bar. */
  private double x(Placed placed, double at) throws Exception {
    return Fx.get(
        () -> view().currentLayout().x(placed.track().seconds(0) + at / rate(placed)) - placed.x());
  }

  private static double rate(Placed placed) {
    return placed.track().editRate().numerator() / (double) placed.track().editRate().denominator();
  }

  private void click(Placed placed, double inBar, double down, int count) throws Exception {
    Fx.run(() -> {
      Node canvas = view().lookup("#timeline-canvas");
      double[] at = view().onCanvas(placed);
      Point2D point = canvas.localToScene(at[0] + inBar, at[1] + down);
      canvas.fireEvent(mouse(MouseEvent.MOUSE_MOVED, point, 0));
      canvas.fireEvent(mouse(MouseEvent.MOUSE_PRESSED, point, count));
    });
  }

  private static MouseEvent mouse(javafx.event.EventType<MouseEvent> type, Point2D at, int count) {
    double x = at.getX();
    double y = at.getY();
    MouseButton button = count == 0 ? MouseButton.NONE : MouseButton.PRIMARY;
    return new MouseEvent(
        type, x, y, x, y, button, count, false, false, false, false, count > 0, false, false, true,
        false, true, null);
  }

  private WritableImage picture() throws Exception {
    return Fx.get(() -> view().lookup("#timeline-canvas").snapshot(null, null));
  }

  private static boolean same(WritableImage one, WritableImage other) {
    for (int y = 0; y < one.getHeight(); y++) {
      for (int x = 0; x < one.getWidth(); x++) {
        if (one.getPixelReader().getArgb(x, y) != other.getPixelReader().getArgb(x, y)) {
          return false;
        }
      }
    }
    return true;
  }
}
