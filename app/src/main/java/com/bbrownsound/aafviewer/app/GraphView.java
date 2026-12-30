package com.bbrownsound.aafviewer.app;

import com.bbrownsound.aafviewer.app.GraphLayout.Box;
import com.bbrownsound.aafviewer.app.GraphLayout.Line;
import com.bbrownsound.aafviewer.core.graph.Graph;
import com.bbrownsound.aafviewer.core.graph.Graph.Link;
import com.bbrownsound.aafviewer.core.graph.Graph.Node;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.geometry.Point2D;
import javafx.geometry.Rectangle2D;
import javafx.scene.AccessibleRole;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;

/** Draws a diagram of boxes and lines, and lets a person move around in it. */
final class GraphView extends Pane {

  private static final double MIN_SCALE = 0.03;
  private static final double MAX_SCALE = 3;

  /** Below this, text is too small to read. */
  private static final double READABLE = 0.55;

  private static final double ARROW = 16;
  private static final double EDGE = 24;
  private static final Font TITLE = Font.font("System", FontWeight.SEMI_BOLD, 13);
  private static final Font SMALL = Font.font("System", 11);

  private final Canvas canvas = new Canvas();
  private final Consumer<Node> onSelect;
  private final Consumer<Node> onOpen;
  private final Consumer<String> onMessage;
  private final Map<String, Double> widths = new HashMap<>();
  private Palette palette = Palette.LIGHT;
  private GraphLayout layout;
  private Object selected;
  private double scale = 1;
  private double left;
  private double top;
  private Point2D pressedAt;
  private boolean dragged;
  private boolean fitted;
  private int layouts;
  private Runnable onArranged = () -> {};

  /**
   * Makes an empty diagram.
   *
   * @param onSelect told when a person selects a box
   * @param onOpen told when a person opens or closes a box
   * @param onMessage told what to say below the diagram
   */
  GraphView(Consumer<Node> onSelect, Consumer<Node> onOpen, Consumer<String> onMessage) {
    this.onSelect = onSelect;
    this.onOpen = onOpen;
    this.onMessage = onMessage;
    setMinSize(0, 0);
    getChildren().add(canvas);
    canvas.widthProperty().bind(widthProperty());
    canvas.heightProperty().bind(heightProperty());
    widthProperty().addListener((o, was, is) -> resized());
    heightProperty().addListener((o, was, is) -> resized());
    canvas.setFocusTraversable(true);
    canvas.setAccessibleRole(AccessibleRole.IMAGE_VIEW);
    canvas.setAccessibleText("Diagram. Use the arrow keys to move between boxes.");
    canvas.addEventHandler(MouseEvent.MOUSE_PRESSED, this::pressed);
    canvas.addEventHandler(MouseEvent.MOUSE_DRAGGED, this::dragged);
    canvas.addEventHandler(MouseEvent.MOUSE_CLICKED, this::clicked);
    canvas.addEventHandler(ScrollEvent.SCROLL, this::scrolled);
    canvas.addEventHandler(KeyEvent.KEY_PRESSED, this::keyPressed);
    canvas.setOnZoom(e -> zoom(e.getZoomFactor(), e.getX(), e.getY()));
    canvas.focusedProperty().addListener((o, was, is) -> draw());
  }

  void setPalette(Palette palette) {
    this.palette = palette;
    draw();
  }

  /** Sets what to do when there are new boxes, before they are drawn. */
  void setOnArranged(Runnable action) {
    onArranged = action;
  }

  GraphLayout currentLayout() {
    return layout;
  }

  Object selected() {
    return selected;
  }

  Canvas canvas() {
    return canvas;
  }

  /** Where a place in the diagram is on the canvas. */
  Point2D onCanvas(double x, double y) {
    return new Point2D((x - left) * scale, (y - top) * scale);
  }

  /** Removes the diagram. */
  void clear() {
    layouts++;
    layout = null;
    selected = null;
    onMessage.accept("");
    draw();
  }

  /**
   * Shows a diagram once it has been arranged, which happens in the background.
   *
   * @param anchor the box to keep in its place, or null to start afresh
   */
  void show(Graph graph, Object anchor) {
    int number = ++layouts;
    // Text can only be measured on this thread.
    Map<Object, Double> needed = new HashMap<>();
    graph.allNodes().forEach(n -> needed.put(n.key(), width(n)));
    Task<GraphLayout> task =
        new Task<>() {
          @Override
          protected GraphLayout call() {
            return GraphLayout.of(graph, n -> needed.get(n.key()));
          }
        };
    task.setOnSucceeded(e -> {
      if (number == layouts) {
        arranged(task.getValue(), anchor);
        onMessage.accept(
            graph.cut() ? "This is only a part of it, because there are too many boxes." : "");
      }
    });
    task.setOnFailed(e -> {
      if (number == layouts) {
        onMessage.accept("This diagram could not be arranged.");
      }
    });
    onMessage.accept("Arranging the diagram…");
    // Arranging deeply nested boxes needs more stack than the usual thread has.
    Thread thread = new Thread(null, task, "arrange-diagram", 16L << 20);
    thread.setDaemon(true);
    thread.start();
  }

  private void arranged(GraphLayout arranged, Object anchor) {
    Box before = layout == null || anchor == null ? null : layout.find(anchor);
    layout = arranged;
    Box after = anchor == null ? null : layout.find(anchor);
    if (before != null && after != null) {
      left += after.area().getMinX() - before.area().getMinX();
      top += after.area().getMinY() - before.area().getMinY();
      fitted = false;
      onArranged.run();
      draw();
    } else {
      onArranged.run();
      start();
    }
  }

  /** Shows everything if it can be read that way, and otherwise the start of it. */
  private void start() {
    fit();
    if (scale < READABLE && !layout.boxes().isEmpty()) {
      Box box = selected == null ? null : layout.find(selected);
      fitted = false;
      scale = READABLE * 1.4;
      center(box == null ? layout.boxes().getFirst() : box);
      // There is nothing before the first boxes, so that room is better used after them.
      left = Math.max(left, -EDGE);
      top = Math.max(top, -EDGE);
      draw();
    }
  }

  void fit() {
    if (layout == null || getWidth() <= 0 || getHeight() <= 0) {
      return;
    }
    double wide = getWidth() / (layout.width() + 2 * EDGE);
    double high = getHeight() / (layout.height() + 2 * EDGE);
    scale = Math.clamp(Math.min(wide, high), MIN_SCALE, 1);
    left = (layout.width() - getWidth() / scale) / 2;
    top = (layout.height() - getHeight() / scale) / 2;
    fitted = true;
    draw();
  }

  private void resized() {
    if (fitted) {
      fit();
    } else {
      draw();
    }
  }

  void zoom(double factor) {
    zoom(factor, getWidth() / 2, getHeight() / 2);
  }

  private void zoom(double factor, double x, double y) {
    double next = Math.clamp(scale * factor, MIN_SCALE, MAX_SCALE);
    left += x / scale - x / next;
    top += y / scale - y / next;
    scale = next;
    fitted = false;
    draw();
  }

  /** Marks a box, and moves it into view if it is not. */
  void highlight(Object key) {
    if (Objects.equals(selected, key)) {
      return;
    }
    selected = key;
    Box box = layout == null || key == null ? null : layout.find(key);
    if (box != null) {
      reveal(box);
    }
    draw();
  }

  private void reveal(Box box) {
    Point2D from = onCanvas(box.area().getMinX(), box.area().getMinY());
    boolean visible =
        from.getX() >= 0
            && from.getY() >= 0
            && from.getX() + 60 <= getWidth()
            && from.getY() + 30 <= getHeight();
    if (!visible) {
      center(box);
    }
  }

  /** Puts a box in the middle, or its top left corner in view if it is larger than that. */
  private void center(Box box) {
    double wide = getWidth() / scale;
    double high = getHeight() / scale;
    Rectangle2D area = box.area();
    left = area.getMinX() - Math.max(EDGE, (wide - area.getWidth()) / 2);
    top = area.getMinY() - Math.max(EDGE, (high - area.getHeight()) / 2);
    fitted = false;
    draw();
  }

  // Mouse and keyboard

  private Box under(MouseEvent event) {
    return layout == null
        ? null
        : layout.at(event.getX() / scale + left, event.getY() / scale + top);
  }

  private void pressed(MouseEvent event) {
    canvas.requestFocus();
    pressedAt = new Point2D(event.getX(), event.getY());
    dragged = false;
  }

  private void dragged(MouseEvent event) {
    Point2D at = new Point2D(event.getX(), event.getY());
    if (pressedAt == null || !dragged && at.distance(pressedAt) < 4) {
      return;
    }
    dragged = true;
    move(at.getX() - pressedAt.getX(), at.getY() - pressedAt.getY());
    pressedAt = at;
  }

  private void move(double x, double y) {
    left -= x / scale;
    top -= y / scale;
    fitted = false;
    draw();
  }

  private void clicked(MouseEvent event) {
    Box box = under(event);
    if (dragged || box == null || event.getButton() != MouseButton.PRIMARY) {
      return;
    }
    select(box);
    boolean onArrow =
        box.node().expandable()
            && event.getX() / scale + left < box.area().getMinX() + GraphLayout.MARGIN + ARROW
            && event.getY() / scale + top < box.area().getMinY() + 30;
    if (onArrow && event.getClickCount() == 1 || !onArrow && event.getClickCount() == 2) {
      onOpen.accept(box.node());
    }
  }

  private void select(Box box) {
    selected = box.node().key();
    canvas.setAccessibleText(box.node().title() + ", " + box.node().subtitle());
    onSelect.accept(box.node());
    draw();
  }

  private void scrolled(ScrollEvent event) {
    if (event.isShortcutDown()) {
      zoom(Math.exp(event.getDeltaY() / 200), event.getX(), event.getY());
    } else {
      move(event.getDeltaX(), event.getDeltaY());
    }
    event.consume();
  }

  private void keyPressed(KeyEvent event) {
    if (layout == null || layout.boxes().isEmpty() || event.isShortcutDown()) {
      return;
    }
    KeyCode key = event.getCode();
    Box current = selected == null ? null : layout.find(selected);
    if (key.isArrowKey()) {
      Box next = current == null ? layout.boxes().getFirst() : neighbour(current, key);
      if (next != null) {
        select(next);
        reveal(next);
      }
    } else if ((key == KeyCode.ENTER || key == KeyCode.SPACE) && current != null) {
      onOpen.accept(current.node());
    } else if (key == KeyCode.PLUS || key == KeyCode.EQUALS || key == KeyCode.ADD) {
      zoom(1.5);
    } else if (key == KeyCode.MINUS || key == KeyCode.SUBTRACT) {
      zoom(1 / 1.5);
    } else {
      return;
    }
    event.consume();
  }

  /** The nearest box in a direction. Boxes straight ahead count as nearer than those aside. */
  private Box neighbour(Box from, KeyCode key) {
    boolean across = key == KeyCode.LEFT || key == KeyCode.RIGHT;
    int sign = key == KeyCode.LEFT || key == KeyCode.UP ? -1 : 1;
    Box best = null;
    double nearest = Double.MAX_VALUE;
    for (Box box : layout.boxes()) {
      double x = box.area().getMinX() - from.area().getMinX();
      double y = box.area().getMinY() - from.area().getMinY();
      double ahead = sign * (across ? x : y);
      double aside = Math.abs(across ? y : x);
      if (ahead > 1 && ahead + 3 * aside < nearest) {
        nearest = ahead + 3 * aside;
        best = box;
      }
    }
    return best;
  }

  // Drawing

  private double width(Node node) {
    double arrow = node.expandable() ? ARROW : 0;
    double widest = Math.max(arrow + width(node.title(), TITLE), width(node.subtitle(), SMALL));
    for (String line : node.lines()) {
      widest = Math.max(widest, width(line, SMALL));
    }
    return Math.max(90, widest + 2 * GraphLayout.MARGIN);
  }

  private double width(String text, Font font) {
    return widths.computeIfAbsent(
        font.getSize() + text,
        k -> {
          Text measured = new Text(text);
          measured.setFont(font);
          return Math.ceil(measured.getLayoutBounds().getWidth());
        });
  }

  private void draw() {
    if (!Platform.isFxApplicationThread()) {
      return;
    }
    GraphicsContext g = canvas.getGraphicsContext2D();
    g.save();
    g.setFill(palette.background());
    g.fillRect(0, 0, getWidth(), getHeight());
    if (layout != null) {
      g.scale(scale, scale);
      g.translate(-left, -top);
      Rectangle2D view =
          new Rectangle2D(left, top, Math.max(1, getWidth() / scale), getHeight() / scale + 1);
      // Boxes with others inside are the ground that lines and other boxes are drawn on.
      drawBoxes(g, view, true);
      layout.lines().stream().filter(l -> !touchesSelected(l)).forEach(l -> draw(g, l, view));
      layout.lines().stream().filter(this::touchesSelected).forEach(l -> draw(g, l, view));
      drawBoxes(g, view, false);
    }
    g.restore();
  }

  private boolean touchesSelected(Line line) {
    return selected != null
        && (line.edge().from().equals(selected) || line.edge().to().equals(selected));
  }

  private void drawBoxes(GraphicsContext g, Rectangle2D view, boolean containers) {
    for (Box box : layout.boxes()) {
      if (box.node().children().isEmpty() != containers && box.area().intersects(view)) {
        draw(g, box);
      }
    }
  }

  private void draw(GraphicsContext g, Box box) {
    Node node = box.node();
    Rectangle2D area = box.area();
    double x = area.getMinX();
    double y = area.getMinY();
    boolean isSelected = node.key().equals(selected);
    Color fill = palette.fill(node.kind());
    boolean container = !node.children().isEmpty();
    g.setFill(container ? palette.background() : fill);
    g.fillRoundRect(x, y, area.getWidth(), area.getHeight(), 8, 8);
    if (container) {
      g.setFill(fill.deriveColor(0, 1, 1, 0.22));
      g.fillRoundRect(x, y, area.getWidth(), area.getHeight(), 8, 8);
      g.setFill(fill);
      g.fillRoundRect(x, y, area.getWidth(), GraphLayout.textHeight(node), 8, 8);
    }
    g.setStroke(isSelected ? palette.selection() : palette.outline());
    g.setLineWidth(isSelected ? Math.max(2.5, 2 / scale) : 1);
    if (node.kind() == Graph.Kind.MISSING) {
      g.setLineDashes(5, 4);
    }
    g.strokeRoundRect(x, y, area.getWidth(), area.getHeight(), 8, 8);
    g.setLineDashes();
    if (scale > 0.25) {
      drawText(g, node, x, y);
    }
  }

  private void drawText(GraphicsContext g, Node node, double x, double y) {
    double textX = x + GraphLayout.MARGIN;
    double base = y + GraphLayout.MARGIN + 13;
    g.setFill(palette.blockText());
    if (node.expandable()) {
      double middle = base - 4.5;
      if (node.expanded()) {
        g.fillPolygon(
            new double[] {textX, textX + 9, textX + 4.5},
            new double[] {middle - 3, middle - 3, middle + 4},
            3);
      } else {
        g.fillPolygon(
            new double[] {textX + 1, textX + 1, textX + 8},
            new double[] {middle - 4.5, middle + 4.5, middle},
            3);
      }
    }
    g.setFont(TITLE);
    g.fillText(node.title(), textX + (node.expandable() ? ARROW : 0), base);
    g.setFont(SMALL);
    if (!node.subtitle().isEmpty()) {
      base += GraphLayout.SUBTITLE;
      g.setGlobalAlpha(0.75);
      g.fillText(node.subtitle(), textX, base);
      g.setGlobalAlpha(1);
    }
    base += 4;
    for (String line : node.lines()) {
      base += GraphLayout.LINE;
      g.fillText(line, textX, base);
    }
  }

  private void draw(GraphicsContext g, Line line, Rectangle2D view) {
    List<Point2D> points = line.points();
    if (points.size() < 2 || !near(points, view)) {
      return;
    }
    boolean marked = touchesSelected(line);
    Link link = line.edge().link();
    Color color = marked ? palette.selection() : palette.line(link);
    g.setStroke(color);
    g.setFill(color);
    g.setLineWidth(marked ? 2.2 : link == Link.SOURCE ? 1.6 : 1.1);
    g.setLineCap(StrokeLineCap.BUTT);
    if (link == Link.REFERS) {
      g.setLineDashes(5, 4);
    }
    g.beginPath();
    g.moveTo(points.getFirst().getX(), points.getFirst().getY());
    points.stream().skip(1).forEach(p -> g.lineTo(p.getX(), p.getY()));
    g.stroke();
    g.setLineDashes();
    int last = points.size() - 1;
    switch (link) {
      // As in UML: a hollow triangle at the class that is extended, a diamond at the owner.
      case EXTENDED_BY -> head(g, points.get(1), points.getFirst(), 11, true);
      case OWNS -> diamond(g, points.getFirst(), points.get(1));
      case SOURCE, REFERS -> head(g, points.get(last - 1), points.get(last), 8, false);
    }
    drawLabel(g, line, marked);
  }

  /** Labels are for the lines of the selected box. All of them together would be unreadable. */
  private void drawLabel(GraphicsContext g, Line line, boolean marked) {
    int count = line.edge().count();
    String label = marked ? line.edge().label() : "";
    if (count > 1) {
      label = (label + " ×" + count).strip();
    }
    if (label.isEmpty() || scale < 0.4) {
      return;
    }
    // At the far end, because lines that leave one box together start in the same place.
    boolean fromSelected = line.edge().from().equals(selected);
    Point2D at = fromSelected || !marked ? line.points().getLast() : line.points().getFirst();
    double width = width(label, SMALL) + 6;
    double x = fromSelected || !marked ? at.getX() - width - 12 : at.getX() + 14;
    g.setFill(palette.background());
    g.setGlobalAlpha(0.9);
    g.fillRect(x, at.getY() - 8, width, 15);
    g.setGlobalAlpha(1);
    g.setFill(marked ? palette.text() : palette.faintText());
    g.setFont(SMALL);
    g.fillText(label, x + 3, at.getY() + 4);
  }

  private static boolean near(List<Point2D> points, Rectangle2D view) {
    double minX = points.stream().mapToDouble(Point2D::getX).min().orElse(0);
    double maxX = points.stream().mapToDouble(Point2D::getX).max().orElse(0);
    double minY = points.stream().mapToDouble(Point2D::getY).min().orElse(0);
    double maxY = points.stream().mapToDouble(Point2D::getY).max().orElse(0);
    return maxX >= view.getMinX()
        && minX <= view.getMaxX()
        && maxY >= view.getMinY()
        && minY <= view.getMaxY();
  }

  private void head(GraphicsContext g, Point2D from, Point2D tip, double size, boolean hollow) {
    Point2D along = tip.subtract(from).normalize().multiply(size);
    Point2D side = new Point2D(-along.getY(), along.getX()).multiply(0.55);
    Point2D base = tip.subtract(along);
    double[] xs = {tip.getX(), base.getX() + side.getX(), base.getX() - side.getX()};
    double[] ys = {tip.getY(), base.getY() + side.getY(), base.getY() - side.getY()};
    fill(g, xs, ys, hollow);
  }

  private void diamond(GraphicsContext g, Point2D at, Point2D toward) {
    Point2D along = toward.subtract(at).normalize().multiply(6);
    Point2D side = new Point2D(-along.getY(), along.getX()).multiply(0.6);
    Point2D middle = at.add(along);
    Point2D end = middle.add(along);
    double[] xs = {at.getX(), middle.getX() + side.getX(), end.getX(), middle.getX() - side.getX()};
    double[] ys = {at.getY(), middle.getY() + side.getY(), end.getY(), middle.getY() - side.getY()};
    fill(g, xs, ys, false);
  }

  private void fill(GraphicsContext g, double[] xs, double[] ys, boolean hollow) {
    if (hollow) {
      g.setFill(palette.background());
      g.fillPolygon(xs, ys, xs.length);
      g.strokePolygon(xs, ys, xs.length);
    } else {
      g.fillPolygon(xs, ys, xs.length);
    }
  }
}
