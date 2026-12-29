package com.bbrownsound.aafviewer.app;

import com.bbrownsound.aafviewer.core.timeline.Block;
import com.bbrownsound.aafviewer.core.timeline.Lane;
import com.bbrownsound.aafviewer.core.timeline.Timeline;
import com.bbrownsound.aafviewer.core.timeline.Track;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Works out where everything on a timeline goes, in pixels from the top left of the content. */
final class TimelineLayout {

  static final double BAR = 28;
  static final double CAPTION = 16;
  static final double PAD = 5;
  static final double MARKER = 12;

  /**
   * A track's row.
   *
   * @param y the top
   */
  record Row(Track track, double y, double height) {}

  /**
   * A block's bar, and the box of details below it when the block is expanded.
   *
   * @param width at least 1, so that no block disappears
   * @param detailsY the top of the details
   * @param detailsHeight zero when the block is not expanded
   */
  record Placed(
      Block block,
      Track track,
      double x,
      double y,
      double width,
      double detailsY,
      double detailsHeight) {

    double right() {
      return x + width;
    }

    boolean contains(double px, double py) {
      return px >= x && px < right() && py >= y && py < y + BAR;
    }
  }

  /** The name of a lane, which stays in view while any part of the lane is. */
  record Caption(String text, double x, double y, double right) {}

  private final Timeline timeline;
  private final Set<Block> expanded;
  private final double scale;
  private final double origin;
  private final List<Row> rows = new ArrayList<>();
  private final List<Placed> blocks = new ArrayList<>();
  private final List<Caption> captions = new ArrayList<>();
  private final double height;

  /**
   * Lays out a timeline.
   *
   * @param scale pixels per second
   */
  TimelineLayout(Timeline timeline, Set<Block> expanded, double scale) {
    this.timeline = timeline;
    this.expanded = expanded;
    this.scale = scale;
    origin = timeline.startSeconds();
    double y = 0;
    for (Track track : timeline.tracks()) {
      double rowHeight =
          PAD + lane(track, track.lane(), y + PAD, 0, Double.POSITIVE_INFINITY) + PAD;
      rows.add(new Row(track, y, rowHeight));
      y += rowHeight;
    }
    height = y;
  }

  List<Row> rows() {
    return rows;
  }

  /** Every bar, with containers before their contents and clips before transitions. */
  List<Placed> blocks() {
    return blocks;
  }

  List<Caption> captions() {
    return captions;
  }

  double height() {
    return height;
  }

  double width() {
    return (timeline.endSeconds() - origin) * scale;
  }

  double x(double seconds) {
    return (seconds - origin) * scale;
  }

  double seconds(double x) {
    return x / scale + origin;
  }

  /** The topmost bar at a point, or null. */
  Placed at(double x, double y) {
    for (int i = blocks.size() - 1; i >= 0; i--) {
      if (blocks.get(i).contains(x, y)) {
        return blocks.get(i);
      }
    }
    return null;
  }

  Placed find(Block block) {
    return blocks.stream().filter(p -> p.block() == block).findFirst().orElse(null);
  }

  /** Places a lane between two edges, and returns its height. */
  private double lane(Track track, Lane lane, double y, double left, double right) {
    double bottom = y + BAR;
    for (Block block : lane.blocks()) {
      if (block.kind() != Block.Kind.TRANSITION) {
        bottom = Math.max(bottom, place(track, block, y, y + BAR, left, right));
      }
    }
    // Transitions lie over the clips they join, so their details go below those of the clips.
    double clipsBottom = bottom;
    for (Block block : lane.blocks()) {
      if (block.kind() == Block.Kind.TRANSITION) {
        bottom = Math.max(bottom, place(track, block, y, clipsBottom, left, right));
      }
    }
    return bottom - y;
  }

  private double place(
      Track track, Block block, double y, double detailsY, double left, double right) {
    double start = x(track.seconds(block.visibleStart()));
    double end = x(track.seconds(block.visibleEnd()));
    if (block.kind() == Block.Kind.MARKER) {
      end = Math.max(end, start + MARKER);
    }
    double from = Math.max(left, start);
    double to = Math.min(right, Math.max(end, from + 1));
    if (to <= from) {
      return y;
    }
    int index = blocks.size();
    blocks.add(null);
    double bottom = detailsY;
    if (expanded.contains(block)) {
      for (Lane lane : block.lanes()) {
        if (!lane.name().isEmpty()) {
          captions.add(new Caption(lane.name(), from, bottom, to));
          bottom += CAPTION;
        }
        bottom += lane(track, lane, bottom, from, to) + PAD;
      }
    }
    blocks.set(index, new Placed(block, track, from, y, to - from, detailsY, bottom - detailsY));
    return bottom;
  }
}
