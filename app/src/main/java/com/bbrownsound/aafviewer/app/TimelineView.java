package com.bbrownsound.aafviewer.app;

import com.bbrownsound.aafviewer.app.TimelineLayout.Placed;
import com.bbrownsound.aafviewer.core.AafObject;
import com.bbrownsound.aafviewer.core.timeline.Block;
import com.bbrownsound.aafviewer.core.timeline.Timeline;
import com.bbrownsound.aafviewer.core.timeline.Track;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.stream.Stream;
import javafx.geometry.Orientation;
import javafx.scene.AccessibleRole;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollBar;
import javafx.scene.control.Separator;
import javafx.scene.control.ToolBar;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;

/**
 * Draws a timeline and lets a person explore it. Only what is in view is drawn, so that long
 * sequences stay quick.
 */
final class TimelineView extends BorderPane {

  private static final double HEADER = 104;
  private static final double RULER = 28;
  private static final double ARROW = 18;

  /** Details narrower than this cannot be read, so expanding a block zooms in to at least this. */
  private static final double READABLE = 320;

  private static final double MAX_SCALE = 5000;
  private static final double[] TICKS = {
    0.04, 0.2, 0.4, 1, 2, 5, 10, 20, 30, 60, 120, 300, 600, 1200, 1800, 3600, 7200, 18000, 36000
  };

  private static final Font LABEL = Font.font("System", FontWeight.SEMI_BOLD, 12);
  private static final Font SMALL = Font.font("System", 11);

  private final Consumer<AafObject> onSelect;
  private final Canvas canvas = new Canvas();
  private final Pane viewport = new Pane(canvas);
  private final ScrollBar across = new ScrollBar();
  private final ScrollBar down = new ScrollBar();
  private final Label status = new Label();
  private final Tooltip tooltip = new Tooltip();
  private final Set<Block> expanded = Collections.newSetFromMap(new IdentityHashMap<>());
  private final Map<String, Double> textWidths = new HashMap<>();
  private Palette palette = Palette.LIGHT;
  private Timeline timeline;
  private TimelineLayout layout;
  private Clock clock;
  private Block selected;
  private AafObject highlighted;
  private double scale = 1;
  private boolean fitted = true;

  TimelineView(Consumer<AafObject> onSelect) {
    this.onSelect = onSelect;
    getStyleClass().add("timeline");
    setTop(toolBar());
    setCenter(content());
    status.getStyleClass().add("status");
    status.setMaxWidth(Double.MAX_VALUE);
    setBottom(status);

    canvas.setId("timeline-canvas");
    canvas.setFocusTraversable(true);
    canvas.setAccessibleRole(AccessibleRole.IMAGE_VIEW);
    canvas.setAccessibleText("Timeline. Use the arrow keys to move between blocks.");
    canvas.addEventHandler(MouseEvent.MOUSE_PRESSED, this::pressed);
    canvas.addEventHandler(MouseEvent.MOUSE_MOVED, this::hovered);
    canvas.addEventHandler(ScrollEvent.SCROLL, this::scrolled);
    canvas.setOnZoom(e -> zoom(e.getZoomFactor(), e.getX()));
    canvas.addEventHandler(KeyEvent.KEY_PRESSED, this::keyPressed);
    canvas.focusedProperty().addListener((o, was, is) -> draw());
    Tooltip.install(canvas, tooltip);
  }

  private ToolBar toolBar() {
    return new ToolBar(
        button("−", "Zoom out", () -> zoom(1 / 1.5)),
        button("+", "Zoom in", () -> zoom(1.5)),
        button("Fit", "Show the whole timeline", this::fit),
        button("Zoom to block", "Fill the view with the selected block", this::zoomToSelected),
        new Separator(),
        button("Expand", "Show what the selected block is made of", () -> expand(selected)),
        button("Collapse all", "Hide all details", this::collapseAll));
  }

  private static Button button(String text, String hint, Runnable action) {
    Button button = new Button(text);
    button.setTooltip(new Tooltip(hint));
    button.setAccessibleText(hint);
    button.setOnAction(e -> action.run());
    return button;
  }

  private GridPane content() {
    GridPane grid = new GridPane();
    viewport.setMinSize(0, 0);
    down.setOrientation(Orientation.VERTICAL);
    grid.add(viewport, 0, 0);
    grid.add(down, 1, 0);
    grid.add(across, 0, 1);
    GridPane.setHgrow(viewport, Priority.ALWAYS);
    GridPane.setVgrow(viewport, Priority.ALWAYS);
    canvas.widthProperty().bind(viewport.widthProperty());
    canvas.heightProperty().bind(viewport.heightProperty());
    viewport.widthProperty().addListener((o, was, is) -> resized());
    viewport.heightProperty().addListener((o, was, is) -> resized());
    across.valueProperty().addListener((o, was, is) -> draw());
    down.valueProperty().addListener((o, was, is) -> draw());
    return grid;
  }

  /** Shows a timeline from the start, with stacked layers already open. */
  void show(Timeline newTimeline) {
    if (newTimeline == timeline) {
      return;
    }
    timeline = newTimeline;
    selected = null;
    layout = null;
    status.setText("");
    if (timeline == null) {
      draw();
      return;
    }
    clock = new Clock(timeline);
    openLayers();
    down.setValue(0);
    fit();
  }

  private void openLayers() {
    timeline.tracks().stream()
        .flatMap(t -> t.lane().blocks().stream())
        .filter(b -> b.kind() == Block.Kind.LAYERS)
        .forEach(expanded::add);
  }

  void setPalette(Palette palette) {
    this.palette = palette;
    draw();
  }

  /** Marks the blocks that stand for an object that was selected elsewhere. */
  void highlight(AafObject object) {
    highlighted = object;
    if (selected != null && selected.object() != object) {
      selected = null;
      status.setText("");
    }
    draw();
  }

  TimelineLayout currentLayout() {
    return layout;
  }

  Block selected() {
    return selected;
  }

  /** Where a block is on the canvas. */
  double[] onCanvas(Placed placed) {
    return new double[] {
      placed.x() - across.getValue() + HEADER, placed.y() - down.getValue() + RULER
    };
  }

  // Layout, zoom and scrolling

  private double viewWidth() {
    return Math.max(1, canvas.getWidth() - HEADER);
  }

  private double viewHeight() {
    return Math.max(1, canvas.getHeight() - RULER);
  }

  private double fitScale() {
    double seconds = timeline.endSeconds() - timeline.startSeconds();
    return seconds <= 0 ? 1 : Math.min(MAX_SCALE, (viewWidth() - 16) / seconds);
  }

  private void resized() {
    if (timeline == null) {
      draw();
    } else if (fitted) {
      fit();
    } else {
      relayout();
    }
  }

  void fit() {
    if (timeline != null) {
      scale = Math.max(1e-6, fitScale());
      fitted = true;
      relayout();
      across.setValue(0);
      draw();
    }
  }

  private void relayout() {
    layout = new TimelineLayout(timeline, expanded, scale);
    adjust(across, layout.width() + 16, viewWidth());
    adjust(down, layout.height(), viewHeight());
    draw();
  }

  private static void adjust(ScrollBar bar, double content, double view) {
    double max = Math.max(0, content - view);
    bar.setMax(max);
    bar.setVisibleAmount(content <= 0 ? 0 : max * Math.min(1, view / content));
    bar.setUnitIncrement(30);
    bar.setBlockIncrement(view * 0.8);
    bar.setValue(Math.clamp(bar.getValue(), 0, max));
    bar.setDisable(max == 0);
  }

  void zoom(double factor) {
    zoom(factor, HEADER + viewWidth() / 2);
  }

  /** Zooms while keeping the moment under a point of the canvas where it is. */
  private void zoom(double factor, double canvasX) {
    if (timeline == null) {
      return;
    }
    double viewX = Math.max(0, canvasX - HEADER);
    double seconds = layout.seconds(across.getValue() + viewX);
    scale = Math.clamp(scale * factor, Math.min(fitScale(), MAX_SCALE), MAX_SCALE);
    fitted = scale <= fitScale();
    relayout();
    scrollTo(across, layout.x(seconds) - viewX);
  }

  private static void scrollTo(ScrollBar bar, double value) {
    bar.setValue(Math.clamp(value, 0, bar.getMax()));
  }

  private void zoomToSelected() {
    Placed placed = selected == null ? null : layout.find(selected);
    if (placed != null) {
      zoomTo(placed, viewWidth() * 0.8);
    }
  }

  private void zoomTo(Placed placed, double width) {
    Block block = placed.block();
    double from = placed.track().seconds(block.visibleStart());
    double seconds = placed.track().seconds(block.visibleEnd()) - from;
    if (seconds <= 0) {
      return;
    }
    scale = Math.clamp(width / seconds, Math.min(fitScale(), MAX_SCALE), MAX_SCALE);
    fitted = false;
    relayout();
    scrollTo(across, layout.x(from) - (viewWidth() - width) / 2);
    reveal(layout.find(block));
  }

  private void scrolled(ScrollEvent event) {
    if (timeline == null) {
      return;
    }
    if (event.isShortcutDown()) {
      zoom(Math.exp(event.getDeltaY() / 200), event.getX());
    } else {
      scrollTo(across, across.getValue() - event.getDeltaX());
      scrollTo(down, down.getValue() - event.getDeltaY());
    }
    event.consume();
  }

  // Selecting and expanding

  private Placed under(MouseEvent event) {
    return layout == null || event.getX() < HEADER || event.getY() < RULER
        ? null
        : layout.at(
            event.getX() - HEADER + across.getValue(), event.getY() - RULER + down.getValue());
  }

  private void pressed(MouseEvent event) {
    canvas.requestFocus();
    if (layout == null || event.getButton() != MouseButton.PRIMARY) {
      return;
    }
    if (event.getX() < HEADER) {
      double y = event.getY() - RULER + down.getValue();
      layout.rows().stream()
          .filter(r -> event.getY() > RULER && y >= r.y() && y < r.y() + r.height())
          .findFirst()
          .ifPresent(r -> onSelect.accept(r.track().slot()));
      return;
    }
    Placed placed = under(event);
    if (placed == null || placed.block().kind() == Block.Kind.GAP) {
      return;
    }
    select(placed);
    double inBar =
        event.getX() - HEADER + across.getValue() - Math.max(placed.x(), across.getValue());
    boolean onArrow = hasArrow(placed) && inBar < ARROW;
    if (onArrow && event.getClickCount() == 1 || !onArrow && event.getClickCount() == 2) {
      toggle(placed.block());
    }
  }

  private void hovered(MouseEvent event) {
    Placed placed = under(event);
    tooltip.setText(
        placed == null
            ? "Click a block to see what it is. Double-click to expand it."
            : describe(placed));
  }

  void select(Placed placed) {
    selected = placed.block();
    highlighted = selected.object();
    String description = describe(placed);
    status.setText(description);
    canvas.setAccessibleText(description);
    onSelect.accept(selected.object());
    draw();
  }

  void toggle(Block block) {
    if (block.expandable() && expanded.contains(block)) {
      expanded.remove(block);
      relayout();
    } else {
      expand(block);
    }
  }

  private void expand(Block block) {
    if (block == null || !block.expandable()) {
      return;
    }
    expanded.add(block);
    relayout();
    Placed placed = layout.find(block);
    if (placed != null && placed.width() < READABLE) {
      zoomTo(placed, Math.min(READABLE, viewWidth() * 0.8));
    } else if (placed != null) {
      reveal(placed);
    }
  }

  private void collapseAll() {
    if (timeline == null) {
      return;
    }
    expanded.clear();
    openLayers();
    relayout();
    if (selected != null && layout.find(selected) == null) {
      selected = null;
      status.setText("");
      draw();
    }
  }

  private void keyPressed(KeyEvent event) {
    if (layout == null || event.isShortcutDown()) {
      return;
    }
    switch (event.getCode()) {
      case LEFT -> move(false, true);
      case RIGHT -> move(true, true);
      case UP -> move(false, false);
      case DOWN -> move(true, false);
      case ENTER, SPACE -> {
        if (selected != null) {
          toggle(selected);
        }
      }
      case PLUS, EQUALS, ADD -> zoom(1.5);
      case MINUS, SUBTRACT -> zoom(1 / 1.5);
      default -> {
        return;
      }
    }
    event.consume();
  }

  /** Selects the nearest block in a direction: along the lane, or up and down across lanes. */
  private void move(boolean forward, boolean along) {
    Stream<Placed> all = layout.blocks().stream().filter(p -> p.block().kind() != Block.Kind.GAP);
    Placed current = selected == null ? null : layout.find(selected);
    if (current == null) {
      all.min(Comparator.comparingDouble(Placed::y).thenComparingDouble(Placed::x))
          .ifPresent(this::selectAndReveal);
      return;
    }
    double sign = forward ? 1 : -1;
    Predicate<Placed> beyond =
        along
            ? p -> p.y() == current.y() && (p.x() - current.x()) * sign > 0
            : p -> (p.y() - current.y()) * sign > 0;
    double middle =
        (Math.max(current.x(), across.getValue())
                + Math.min(current.right(), across.getValue() + viewWidth()))
            / 2;
    Comparator<Placed> nearest =
        along
            ? Comparator.comparingDouble(p -> Math.abs(p.x() - current.x()))
            : Comparator.<Placed>comparingDouble(p -> Math.abs(p.y() - current.y()))
                .thenComparingDouble(p -> distance(p, middle));
    all.filter(beyond).min(nearest).ifPresent(this::selectAndReveal);
  }

  private static double distance(Placed placed, double x) {
    return Math.max(0, Math.max(placed.x() - x, x - placed.right()));
  }

  private void selectAndReveal(Placed placed) {
    select(placed);
    reveal(placed);
  }

  private void reveal(Placed placed) {
    double left = across.getValue();
    if (placed.right() < left + 20 || placed.x() > left + viewWidth() - 20) {
      scrollTo(across, placed.x() - viewWidth() / 4);
    }
    double top = down.getValue();
    double bottom = Math.min(placed.detailsY() + placed.detailsHeight(), placed.y() + viewHeight());
    if (placed.y() < top) {
      scrollTo(down, placed.y() - TimelineLayout.PAD);
    } else if (bottom > top + viewHeight()) {
      scrollTo(down, bottom - viewHeight());
    }
  }

  private String describe(Placed placed) {
    Block block = placed.block();
    Track track = placed.track();
    double from = track.seconds(block.start());
    double to = track.seconds(block.start() + block.length());
    String kind =
        switch (block.kind()) {
          case CLIP -> "Clip";
          case EFFECT -> "Effect";
          case TRANSITION -> "Transition";
          case LAYERS -> "Layers";
          case CHOICE -> "Choice of versions";
          case LAYER_REFERENCE -> "Shows";
          case SOURCE -> "Source";
          case TIMECODE -> "Timecode";
          case MARKER -> "Marker";
          case GAP -> "Gap";
          case OTHER -> "Other";
        };
    StringBuilder text = new StringBuilder(kind);
    if (!block.label().isEmpty() && !block.label().equals(kind)) {
      text.append(": ").append(block.label());
    }
    if (!block.detail().isEmpty()) {
      text.append(" (").append(block.detail()).append(')');
    }
    text.append("  |  ").append(clock.at(from));
    if (block.length() > 0) {
      text.append(" to ").append(clock.at(to));
      text.append(
          "  |  %.2f s, %,d units at %s a second"
              .formatted(to - from, block.length(), track.editRate()));
    }
    return text.toString();
  }

  // Drawing

  private void draw() {
    GraphicsContext g = canvas.getGraphicsContext2D();
    double width = canvas.getWidth();
    double height = canvas.getHeight();
    g.setFill(palette.background());
    g.fillRect(0, 0, width, height);
    if (layout == null) {
      return;
    }
    if (timeline.tracks().isEmpty()) {
      g.setFill(palette.faintText());
      g.setFont(LABEL);
      g.fillText("This mob has no tracks.", 24, 48);
      return;
    }
    double left = across.getValue();
    double top = down.getValue();
    g.save();
    g.beginPath();
    g.rect(HEADER, RULER, width - HEADER, height - RULER);
    g.clip();
    g.translate(HEADER - left, RULER - top);
    drawRows(g, left, viewWidth());
    for (Placed p : layout.blocks()) {
      double bottom = Math.max(p.y() + TimelineLayout.BAR, p.detailsY() + p.detailsHeight());
      if (p.right() >= left && p.x() <= left + viewWidth()) {
        if (bottom >= top && p.y() <= top + viewHeight()) {
          drawBlock(g, p, left);
        }
      }
    }
    g.setFont(SMALL);
    g.setFill(palette.faintText());
    for (TimelineLayout.Caption c : layout.captions()) {
      double x = Math.max(c.x(), left) + 6;
      if (c.y() + TimelineLayout.CAPTION >= top && c.y() <= top + viewHeight()) {
        drawText(g, c.text(), x, c.y() + 12, Math.min(c.right(), left + viewWidth()) - x);
      }
    }
    g.restore();
    drawRuler(g, left, width);
    drawHeader(g, top, height);
  }

  private void drawRows(GraphicsContext g, double left, double width) {
    List<TimelineLayout.Row> rows = layout.rows();
    for (int i = 0; i < rows.size(); i++) {
      TimelineLayout.Row row = rows.get(i);
      g.setFill(i % 2 == 0 ? palette.background() : palette.alternate());
      g.fillRect(left, row.y(), width, row.height());
      g.setFill(palette.line());
      g.fillRect(left, row.y() + row.height() - 1, width, 1);
    }
  }

  private void drawBlock(GraphicsContext g, Placed p, double left) {
    Block block = p.block();
    double from = Math.max(p.x(), left - 4);
    double width = Math.min(p.right(), left + viewWidth() + 4) - from;
    if (p.detailsHeight() > 0) {
      g.setFill(palette.details());
      g.fillRect(from, p.detailsY(), width, p.detailsHeight());
      g.setFill(palette.fill(block, p.track()));
      g.fillRect(from, p.detailsY() + p.detailsHeight() - 2, width, 2);
    }
    boolean marked = block == selected || highlighted != null && block.object() == highlighted;
    switch (block.kind()) {
      case GAP -> {
        return;
      }
      case MARKER -> {
        g.setFill(palette.fill(block, p.track()));
        g.fillPolygon(
            new double[] {p.x(), p.x() + TimelineLayout.MARKER, p.x()},
            new double[] {p.y() + 4, p.y() + 10, p.y() + 16},
            3);
        g.fillRect(p.x(), p.y() + 4, 2, TimelineLayout.BAR - 4);
        if (marked) {
          outline(g, p.x() - 3, p.y() + 1, TimelineLayout.MARKER + 6);
        }
        return;
      }
      case TRANSITION -> {
        g.setFill(palette.fill(block, p.track()).deriveColor(0, 1, 1, 0.9));
        g.fillRect(p.x(), p.y() + 6, p.width(), TimelineLayout.BAR - 12);
        g.setStroke(palette.blockText());
        g.setLineWidth(1);
        if (p.width() > 6) {
          g.strokeLine(p.x(), p.y() + TimelineLayout.BAR - 6, p.right(), p.y() + 6);
        }
      }
      default -> {
        // One pixel is left free, so that neighbours do not run together.
        g.setFill(palette.fill(block, p.track()));
        g.fillRect(from, p.y(), Math.max(1, width - 1), TimelineLayout.BAR);
      }
    }
    if (marked) {
      outline(g, from, p.y(), Math.max(3, width - 1));
    }
    double x = Math.max(p.x(), left) + 5;
    if (hasArrow(p)) {
      drawArrow(g, x, p.y() + TimelineLayout.BAR / 2, p.detailsHeight() > 0);
      x += ARROW - 5;
    }
    g.setFill(palette.blockText());
    g.setFont(LABEL);
    double room = Math.min(p.right(), left + viewWidth()) - x - 4;
    String text = block.detail().isEmpty() ? block.label() : block.label() + "  " + block.detail();
    drawText(g, text, x, p.y() + 18, room);
  }

  private void outline(GraphicsContext g, double x, double y, double width) {
    g.setStroke(palette.selection());
    g.setLineWidth(canvas.isFocused() ? 3 : 2);
    g.strokeRect(x + 1, y + 1, Math.max(1, width - 2), TimelineLayout.BAR - 2);
  }

  private static boolean hasArrow(Placed p) {
    return p.block().expandable() && p.width() >= 26;
  }

  private void drawArrow(GraphicsContext g, double x, double middle, boolean open) {
    g.setFill(palette.blockText());
    if (open) {
      g.fillPolygon(
          new double[] {x, x + 9, x + 4.5}, new double[] {middle - 3, middle - 3, middle + 4}, 3);
    } else {
      g.fillPolygon(
          new double[] {x + 1, x + 8, x + 1}, new double[] {middle - 4.5, middle, middle + 4.5}, 3);
    }
  }

  private void drawRuler(GraphicsContext g, double left, double width) {
    g.setFill(palette.alternate());
    g.fillRect(HEADER, 0, width - HEADER, RULER);
    g.setFont(SMALL);
    double step = TICKS[TICKS.length - 1];
    for (double tick : TICKS) {
      if (tick * scale >= 96) {
        step = tick;
        break;
      }
    }
    double start = timeline.startSeconds();
    long first = (long) Math.floor((layout.seconds(left) - start) / step);
    g.save();
    g.beginPath();
    g.rect(HEADER, 0, width - HEADER, RULER);
    g.clip();
    for (long i = first; ; i++) {
      double seconds = start + i * step;
      double x = layout.x(seconds) - left + HEADER;
      if (x > width) {
        break;
      }
      g.setFill(palette.line());
      g.fillRect(x, 8, 1, RULER - 8);
      g.setFill(palette.faintText());
      g.fillText(clock.at(seconds), x + 4, 18);
    }
    g.restore();
    g.setFill(palette.line());
    g.fillRect(0, RULER - 1, width, 1);
  }

  private void drawHeader(GraphicsContext g, double top, double height) {
    g.setFill(palette.alternate());
    g.fillRect(0, 0, HEADER, height);
    g.save();
    g.beginPath();
    g.rect(0, RULER, HEADER, height - RULER);
    g.clip();
    for (TimelineLayout.Row row : layout.rows()) {
      double y = row.y() - top + RULER;
      if (y > height || y + row.height() < RULER) {
        continue;
      }
      if (row.track().slot() == highlighted) {
        g.setFill(palette.selection());
        g.fillRect(0, y, 3, row.height() - 1);
      }
      g.setFill(palette.text());
      g.setFont(LABEL);
      drawText(g, row.track().name(), 12, y + 17, HEADER - 18);
      g.setFill(palette.faintText());
      g.setFont(SMALL);
      drawText(g, kindName(row.track().kind()), 12, y + 31, HEADER - 18);
      g.setFill(palette.line());
      g.fillRect(0, y + row.height() - 1, HEADER, 1);
    }
    g.restore();
    g.setFill(palette.line());
    g.fillRect(HEADER - 1, 0, 1, height);
  }

  private static String kindName(Track.Kind kind) {
    String name = kind.name().toLowerCase(Locale.ROOT);
    return Character.toUpperCase(name.charAt(0)) + name.substring(1);
  }

  /** Draws text, cut short with an ellipsis when there is not enough room. */
  private void drawText(GraphicsContext g, String text, double x, double y, double room) {
    if (room < 10 || text.isEmpty()) {
      return;
    }
    double width = textWidths.computeIfAbsent(g.getFont().getSize() + text, k -> width(g, text));
    if (width <= room) {
      g.fillText(text, x, y);
      return;
    }
    int fits = (int) (text.length() * (room - 10) / width);
    if (fits > 0) {
      g.fillText(text.substring(0, fits).stripTrailing() + "…", x, y, room);
    }
  }

  private static double width(GraphicsContext g, String text) {
    Text measured = new Text(text);
    measured.setFont(g.getFont());
    return measured.getLayoutBounds().getWidth();
  }
}
