package com.bbrownsound.aafviewer.app;

import com.bbrownsound.aafviewer.app.TimelineLayout.Placed;
import com.bbrownsound.aafviewer.core.AafObject;
import com.bbrownsound.aafviewer.core.timeline.Block;
import com.bbrownsound.aafviewer.core.timeline.Curve;
import java.util.stream.Collectors;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;

/** Draws the volume, pan and fades of a block over its bar, and finds them under the pointer. */
final class Levels {

  /** A line on a narrower block could not be read. */
  private static final double NARROWEST = 24;

  /** How far apart, in pixels, the values of a line are worked out. */
  private static final double STEP = 3;

  /** Points closer together than this would hide the line. */
  private static final double POINT_ROOM = 9;

  private static final double REACH = 5;
  private static final double INSET = 3;

  /** The volume at the top of a bar: +12 dB, which is as far as most faders go. */
  private static final double LOUDEST = Math.pow(10, 12 / 20.0);

  /** What is under the pointer: a point of a curve, or the line between two. */
  record Hit(AafObject object, String text) {}

  private Levels() {}

  static boolean canShow(Placed placed) {
    return placed.width() >= NARROWEST && !placed.block().curves().isEmpty();
  }

  /**
   * Draws the levels of a block.
   *
   * @param left the first pixel of the content that is in view
   * @param right the last one
   * @param marked the object that is selected, or null
   */
  static void draw(
      GraphicsContext g,
      Palette palette,
      TimelineLayout layout,
      Placed placed,
      double left,
      double right,
      AafObject marked) {
    double from = Math.max(left, placed.x());
    double to = Math.min(right, placed.right() - 1);
    if (to <= from) {
      return;
    }
    Scale scale = new Scale(layout, placed);
    g.save();
    g.beginPath();
    g.rect(from, placed.y(), to - from, TimelineLayout.BAR);
    g.clip();
    for (Curve curve : placed.block().curves()) {
      boolean selected = marked != null && curve.source() == marked;
      Color color = selected ? palette.selection() : palette.level(curve.kind());
      g.setStroke(color);
      g.setLineWidth(selected ? 2.5 : 1.5);
      if (curve.kind() == Curve.Kind.PAN) {
        g.setLineDashes(5, 3);
      }
      line(g, curve, scale, from, to);
      g.setLineDashes();
      points(g, palette, curve, scale, from, to, marked);
    }
    g.restore();
  }

  private static void line(GraphicsContext g, Curve curve, Scale scale, double from, double to) {
    g.beginPath();
    double x = from;
    double y = scale.y(curve, drawn(curve, scale.at(x)));
    boolean drawing = false;
    while (x < to) {
      double nextX = Math.min(to, next(curve, scale, x));
      double nextY = scale.y(curve, drawn(curve, scale.at(nextX)));
      if (Double.isNaN(nextY) || Double.isNaN(y)) {
        drawing = false;
      } else {
        // Lines that stay level are common, and need no point in the middle.
        double following = Math.min(to, next(curve, scale, nextX));
        boolean level =
            nextY == y && scale.y(curve, drawn(curve, scale.at(following))) == y && nextX < to;
        if (!drawing) {
          g.moveTo(x, y);
          drawing = true;
        }
        if (!level) {
          g.lineTo(nextX, nextY);
        }
      }
      x = nextX;
      y = nextY;
    }
    g.stroke();
  }

  /** The next place to work out a value: a step further, or a point if that comes first. */
  private static double next(Curve curve, Scale scale, double x) {
    if (curve.isFixed()) {
      return Double.MAX_VALUE;
    }
    int index = curve.indexAfter(scale.at(x));
    double point =
        index < curve.points().size() ? scale.x(curve.points().get(index).at()) : Double.MAX_VALUE;
    boolean straight = curve.shape() == Curve.Shape.LINEAR && curve.kind() != Curve.Kind.VOLUME;
    double step = straight ? Double.MAX_VALUE : x + STEP;
    return point > x + 0.5 ? Math.min(step, point) : x + STEP;
  }

  /**
   * The value to draw. The ends of a fade are known even when its shape is not, so that one gets a
   * straight line.
   */
  private static double drawn(Curve curve, double at) {
    double value = curve.valueAt(at);
    Curve.Point first = curve.points().getFirst();
    Curve.Point last = curve.points().getLast();
    boolean fade = curve.kind() == Curve.Kind.FADE_IN || curve.kind() == Curve.Kind.FADE_OUT;
    if (!Double.isNaN(value) || !fade || at < first.at() || at > last.at()) {
      return value;
    }
    double part = (at - first.at()) / (last.at() - first.at());
    return first.value() + part * (last.value() - first.value());
  }

  private static void points(
      GraphicsContext g,
      Palette palette,
      Curve curve,
      Scale scale,
      double from,
      double to,
      AafObject marked) {
    int first = Math.max(0, curve.indexAfter(scale.at(from - REACH)) - 1);
    int end = curve.indexAfter(scale.at(to + REACH));
    boolean room = end - first <= 1 + (to - from) / POINT_ROOM;
    for (int i = first; i < end; i++) {
      Curve.Point point = curve.points().get(i);
      boolean selected = point.object() == marked;
      if (point.object() != curve.source() && (room || selected)) {
        double size = selected ? 8 : 5;
        g.setFill(selected ? palette.selection() : palette.level(curve.kind()));
        g.fillOval(
            scale.x(point.at()) - size / 2, scale.y(curve, point.value()) - size / 2, size, size);
      }
      if (selected && !room) {
        break;
      }
    }
  }

  /** The point or line of a block at a place in the content, or null. */
  static Hit at(TimelineLayout layout, Placed placed, double x, double y) {
    if (!canShow(placed)) {
      return null;
    }
    Scale scale = new Scale(layout, placed);
    Hit line = null;
    for (Curve curve : placed.block().curves()) {
      double at = scale.at(x);
      int after = curve.indexAfter(at);
      for (int i = Math.max(0, after - 1); i < Math.min(after + 1, curve.points().size()); i++) {
        Curve.Point point = curve.points().get(i);
        if (point.object() != curve.source()
            && Math.abs(scale.x(point.at()) - x) <= REACH
            && Math.abs(scale.y(curve, point.value()) - y) <= REACH) {
          return new Hit(point.object(), curve.describe(point.value()));
        }
      }
      double value = drawn(curve, at);
      if (line == null && Math.abs(scale.y(curve, value) - y) <= REACH) {
        line = new Hit(curve.source(), curve.describe(curve.valueAt(at)));
      }
    }
    return line;
  }

  /** All the values of a block under the pointer, for the hint. Empty when there are none. */
  static String describe(TimelineLayout layout, Placed placed, double x) {
    if (!canShow(placed)) {
      return "";
    }
    double at = new Scale(layout, placed).at(x);
    return placed.block().curves().stream()
        .filter(c -> !Double.isNaN(drawn(c, at)))
        .map(c -> c.describe(c.valueAt(at)))
        .collect(Collectors.joining("\n"));
  }

  /** Whether an object is a point or a line of a block. */
  static boolean holds(Block block, AafObject object) {
    return block.curves().stream()
        .anyMatch(
            c -> c.source() == object || c.points().stream().anyMatch(p -> p.object() == object));
  }

  /** Turns positions and values into places on the bar. */
  private static final class Scale {

    private final double start;
    private final double left;
    private final double pixels;
    private final double top;
    private final double height;

    Scale(TimelineLayout layout, Placed placed) {
      Block block = placed.block();
      start = block.start();
      left = layout.x(placed.track().seconds(block.start()));
      double right = layout.x(placed.track().seconds(block.start() + block.length()));
      pixels = Math.max(1e-12, (right - left) / Math.max(1, block.length()));
      // A transition is drawn lower than other bars.
      double inset = block.kind() == Block.Kind.TRANSITION ? 6 : INSET;
      top = placed.y() + inset;
      height = TimelineLayout.BAR - 2 * inset;
    }

    double x(double at) {
      return left + (at - start) * pixels;
    }

    double at(double x) {
      return start + (x - left) / pixels;
    }

    double y(Curve curve, double value) {
      double part =
          switch (curve.kind()) {
            // The third root spreads quiet sounds out like a fader, and has a place for silence.
            case VOLUME -> Math.cbrt(Math.min(value, LOUDEST) / LOUDEST);
            // Left is at the top, as in the pan lanes of editing applications.
            case PAN -> 1 - value;
            case FADE_IN, FADE_OUT -> value;
          };
      return top + (1 - part) * height;
    }
  }
}
