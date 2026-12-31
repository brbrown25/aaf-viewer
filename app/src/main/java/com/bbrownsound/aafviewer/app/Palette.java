package com.bbrownsound.aafviewer.app;

import com.bbrownsound.aafviewer.core.graph.Graph;
import com.bbrownsound.aafviewer.core.timeline.Block;
import com.bbrownsound.aafviewer.core.timeline.Curve;
import com.bbrownsound.aafviewer.core.timeline.Track;
import javafx.scene.paint.Color;

/** The colours of the timeline and the diagrams, for a light or a dark window. */
record Palette(
    Color background,
    Color alternate,
    Color line,
    Color text,
    Color faintText,
    Color blockText,
    Color details,
    Color picture,
    Color sound,
    Color effect,
    Color transition,
    Color layers,
    Color source,
    Color neutral,
    Color marker,
    Color selection) {

  static final Palette LIGHT =
      new Palette(
          Color.web("#ffffff"),
          Color.web("#f6f7f9"),
          Color.web("#d5d9e0"),
          Color.web("#1f2430"),
          Color.web("#5b6475"),
          Color.web("#151922"),
          Color.web("#1f2430", 0.05),
          Color.web("#a9c7f5"),
          Color.web("#a8dcb8"),
          Color.web("#d3bdf2"),
          Color.web("#f6cf80"),
          Color.web("#c9d2e3"),
          Color.web("#a5dbe0"),
          Color.web("#dde1e8"),
          Color.web("#e0564a"),
          Color.web("#d9480f"));

  static final Palette DARK =
      new Palette(
          Color.web("#1b1e25"),
          Color.web("#20242c"),
          Color.web("#3a404c"),
          Color.web("#e8ebf1"),
          Color.web("#a3abba"),
          Color.web("#f4f6fa"),
          Color.web("#ffffff", 0.05),
          Color.web("#2f5a96"),
          Color.web("#2c6b45"),
          Color.web("#674a96"),
          Color.web("#8a6118"),
          Color.web("#454e60"),
          Color.web("#1f6a72"),
          Color.web("#3b414d"),
          Color.web("#e0665b"),
          Color.web("#ffa94d"));

  Color fill(Block block, Track track) {
    return switch (block.kind()) {
      case CLIP -> track.kind() == Track.Kind.SOUND ? sound : picture;
      case EFFECT -> effect;
      case TRANSITION -> transition;
      case LAYERS, CHOICE -> layers;
      case SOURCE -> source;
      case MARKER -> marker;
      case LAYER_REFERENCE, TIMECODE, OTHER -> neutral;
      case GAP -> Color.TRANSPARENT;
    };
  }

  /** The colour of a line over a block. Pan is dashed as well, so colour is not the only sign. */
  Color level(Curve.Kind kind) {
    return kind == Curve.Kind.PAN ? selection.interpolate(blockText, 0.45) : blockText;
  }

  /** The colour of a waveform. It is faint, so that names and levels stay readable over it. */
  Color waveform() {
    return blockText.deriveColor(0, 1, 1, 0.35);
  }

  /** The colour of a box in a diagram. */
  Color fill(Graph.Kind kind) {
    return switch (kind) {
      case SEQUENCE -> effect;
      case CLIP, CLASS -> picture;
      case SOURCE -> source;
      case DEFINITION -> transition;
      case OBJECT, UNUSED_CLASS -> neutral;
      case MISSING -> background;
    };
  }

  /** The colour of a line in a diagram. */
  Color line(Graph.Link link) {
    return link == Graph.Link.SOURCE ? text : faintText;
  }

  /** The colour of the edge of a box in a diagram. */
  Color outline() {
    return faintText;
  }
}
