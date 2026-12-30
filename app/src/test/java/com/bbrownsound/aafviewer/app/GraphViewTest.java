package com.bbrownsound.aafviewer.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bbrownsound.aafviewer.app.GraphLayout.Box;
import com.bbrownsound.aafviewer.core.graph.Graph;
import com.bbrownsound.aafviewer.core.graph.Graph.Edge;
import com.bbrownsound.aafviewer.core.graph.Graph.Kind;
import com.bbrownsound.aafviewer.core.graph.Graph.Link;
import com.bbrownsound.aafviewer.core.graph.Graph.Node;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import javafx.event.Event;
import javafx.event.EventType;
import javafx.geometry.Point2D;
import javafx.scene.Scene;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.input.ZoomEvent;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class GraphViewTest {

  private final List<Object> selected = new ArrayList<>();
  private final List<Object> opened = new ArrayList<>();
  private String message = "";
  private Stage stage;
  private GraphView view;

  @BeforeAll
  static void start() throws Exception {
    Fx.start();
  }

  @BeforeEach
  void open() throws Exception {
    Fx.run(() -> {
      view = new GraphView(n -> selected.add(n.key()), n -> opened.add(n.key()), m -> message = m);
      stage = new Stage();
      stage.setScene(new Scene(view, 700, 500));
      stage.show();
    });
    Fx.settle(stage);
  }

  @AfterEach
  void close() throws Exception {
    Fx.run(() -> stage.close());
  }

  static Graph oneOf(Kind... kinds) {
    return new Graph(Arrays.stream(kinds).map(k -> node(k, k)).toList(), List.of(), false);
  }

  private static Node node(Object key, Kind kind) {
    return new Node(key, kind, "Box " + key, "", List.of(), List.of(), true, false);
  }

  /** Four boxes in a square, which lines keep in their places. */
  private static Graph square() {
    return new Graph(
        List.of(
            node("a", Kind.OBJECT),
            node("b", Kind.OBJECT),
            node("c", Kind.OBJECT),
            node("d", Kind.OBJECT)),
        List.of(new Edge("a", "b", Link.SOURCE, "", 1), new Edge("c", "d", Link.SOURCE, "", 1)),
        false);
  }

  private GraphLayout show(Graph graph) throws Exception {
    GraphLayout before = view.currentLayout();
    Fx.run(() -> view.show(graph, null));
    return Fx.waitForValue(() -> view.currentLayout() == before ? null : view.currentLayout());
  }

  @Test
  void drawsEveryKindOfBoxAndLineInItsOwnWay() throws Exception {
    List<Edge> edges = new ArrayList<>();
    Link[] links = Link.values();
    for (int i = 0; i < links.length; i++) {
      edges.add(new Edge(Kind.values()[i], Kind.values()[i + 4], links[i], "line " + i, i + 1));
    }
    GraphLayout layout = show(new Graph(oneOf(Kind.values()).nodes(), edges, false));
    assertEquals(Kind.values().length, layout.boxes().size());
    assertEquals(links.length, layout.lines().size());
    Fx.screenshot(stage, "diagram-kinds");
    Fx.run(() -> view.setPalette(Palette.DARK));
    for (Kind kind : Kind.values()) {
      Fx.run(() -> view.highlight(kind));
      Box box = layout.find(kind);
      Point2D inside = view.onCanvas(box.area().getMaxX() - 5, box.area().getMaxY() - 5);
      assertEquals(
          Palette.DARK.fill(kind),
          Fx.get(() ->
              view.canvas()
                  .snapshot(null, null)
                  .getPixelReader()
                  .getColor((int) inside.getX(), (int) inside.getY())));
    }
  }

  @Test
  void draggingMovesTheDiagramWithoutSelecting() throws Exception {
    Box box = show(square()).boxes().getFirst();
    Point2D before = corner(box);
    Point2D at = before.add(40, 12);
    mouse(MouseEvent.MOUSE_PRESSED, at, 1);
    // A hand that shakes a little is not dragging.
    mouse(MouseEvent.MOUSE_DRAGGED, at.add(2, 1), 1);
    assertEquals(before, corner(box));
    mouse(MouseEvent.MOUSE_DRAGGED, at.add(30, 20), 1);
    mouse(MouseEvent.MOUSE_DRAGGED, at.add(31, 21), 1);
    mouse(MouseEvent.MOUSE_CLICKED, at.add(31, 21), 1);
    assertEquals(before.getX() + 31, corner(box).getX(), 0.01);
    assertEquals(before.getY() + 21, corner(box).getY(), 0.01);
    assertTrue(selected.isEmpty());
  }

  @Test
  void clicksSelectAndOpen() throws Exception {
    Box box = show(square()).boxes().getFirst();
    Point2D corner = corner(box);
    click(new Point2D(1, 1), 1);
    assertTrue(selected.isEmpty());
    click(corner.add(60, 15), 1);
    assertEquals(List.of("a"), selected);
    assertTrue(opened.isEmpty());
    click(corner.add(60, 15), 2);
    click(corner.add(12, 15), 1);
    // The second click of a double-click on the arrow does not close the box again.
    click(corner.add(12, 15), 2);
    assertEquals(List.of("a", "a"), opened);
  }

  @Test
  void scrollingMovesAndZooms() throws Exception {
    Box box = show(square()).boxes().getFirst();
    Point2D before = corner(box);
    scroll(-15, -25, false);
    assertEquals(before.getX() - 15, corner(box).getX(), 0.01);
    assertEquals(before.getY() - 25, corner(box).getY(), 0.01);

    double scale = MainWindowTest.scale(view);
    scroll(0, 40, true);
    assertTrue(MainWindowTest.scale(view) > scale);
    double nearer = MainWindowTest.scale(view);
    fire(
        new ZoomEvent(
            ZoomEvent.ZOOM, 9, 9, 9, 9, false, false, false, false, false, false, 0.5, 0.5, null));
    assertEquals(nearer / 2, MainWindowTest.scale(view), 0.001);
  }

  @Test
  void arrowKeysGoToTheNearestBoxThatWay() throws Exception {
    key(KeyCode.RIGHT, false);
    assertTrue(selected.isEmpty());
    show(square());
    key(KeyCode.ENTER, false);
    assertTrue(opened.isEmpty());
    for (KeyCode code :
        List.of(KeyCode.DOWN, KeyCode.RIGHT, KeyCode.DOWN, KeyCode.LEFT, KeyCode.UP, KeyCode.UP)) {
      key(code, false);
    }
    // Nothing is above the first box, so the last key does nothing.
    assertEquals(List.of("a", "b", "d", "c", "a"), selected);
    key(KeyCode.SPACE, false);
    assertEquals(List.of("a"), opened);

    double scale = MainWindowTest.scale(view);
    key(KeyCode.EQUALS, true);
    key(KeyCode.A, false);
    assertEquals(scale, MainWindowTest.scale(view));
    key(KeyCode.ADD, false);
    key(KeyCode.EQUALS, false);
    assertEquals(scale * 2.25, MainWindowTest.scale(view), 0.001);
    key(KeyCode.SUBTRACT, false);
    assertEquals(scale * 1.5, MainWindowTest.scale(view), 0.001);
  }

  @Test
  void aBoxOutOfSightIsMovedIntoView() throws Exception {
    Box box = show(square()).find("d");
    scroll(-5000, 0, false);
    assertTrue(corner(box).getX() < 0);
    Fx.run(() -> view.highlight("d"));
    Point2D corner = corner(box);
    assertTrue(corner.getX() > 0 && corner.getX() < view.getWidth(), corner::toString);
  }

  @Test
  void aFittedDiagramStaysFitted() throws Exception {
    show(square());
    Fx.run(() -> view.fit());
    double before = MainWindowTest.scale(view);
    Fx.run(() -> view.resize(200, 150));
    assertTrue(MainWindowTest.scale(view) < before);
  }

  @Test
  void saysWhenSomethingIsLeftOutOrWrong() throws Exception {
    show(new Graph(square().nodes(), List.of(), true));
    assertTrue(Fx.get(() -> message).contains("only a part"), message);
    // A line that is null cannot be arranged.
    Fx.run(() -> view.show(new Graph(square().nodes(), Arrays.asList((Edge) null), false), null));
    Fx.waitFor(() -> message.equals("This diagram could not be arranged."));
  }

  private Point2D corner(Box box) {
    return view.onCanvas(box.area().getMinX(), box.area().getMinY());
  }

  private void click(Point2D at, int count) throws Exception {
    mouse(MouseEvent.MOUSE_PRESSED, at, count);
    mouse(MouseEvent.MOUSE_CLICKED, at, count);
  }

  private void mouse(EventType<MouseEvent> type, Point2D at, int count) throws Exception {
    double x = at.getX();
    double y = at.getY();
    fire(
        new MouseEvent(
            type,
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
  }

  private void scroll(double x, double y, boolean shortcut) throws Exception {
    // The shortcut key is Command on a Mac and Control elsewhere.
    fire(
        new ScrollEvent(
            ScrollEvent.SCROLL,
            9,
            9,
            9,
            9,
            false,
            shortcut,
            false,
            shortcut,
            false,
            false,
            x,
            y,
            x,
            y,
            ScrollEvent.HorizontalTextScrollUnits.NONE,
            0,
            ScrollEvent.VerticalTextScrollUnits.NONE,
            0,
            0,
            null));
  }

  private void key(KeyCode code, boolean shortcut) throws Exception {
    fire(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, shortcut, false, shortcut));
  }

  private void fire(Event event) throws Exception {
    Fx.run(() -> view.canvas().fireEvent(event));
  }
}
