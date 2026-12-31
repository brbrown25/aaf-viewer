package com.bbrownsound.aafviewer.core.timeline;

import com.bbrownsound.aafviewer.core.AafObject;
import java.util.List;
import java.util.function.Supplier;

/**
 * One stretch of a track. Times are in the track's edit units, also for blocks inside other blocks.
 */
public final class Block {

  /** What a block stands for, which decides how it looks. */
  public enum Kind {
    CLIP,
    EFFECT,
    TRANSITION,
    /** Layers that are combined, such as a stack of video tracks. */
    LAYERS,
    /** Several versions of the same thing, one of which is used. */
    CHOICE,
    /** A stand-in for what another layer shows. */
    LAYER_REFERENCE,
    /** One step on the way from a clip back to where it was recorded. */
    SOURCE,
    TIMECODE,
    MARKER,
    GAP,
    OTHER
  }

  private final Kind kind;
  private final String label;
  private final String detail;
  private final AafObject object;
  private final long start;
  private final long length;
  private final boolean expandable;
  private final Supplier<List<Lane>> laneSource;
  private long visibleStart;
  private long visibleEnd;
  private List<Lane> lanes;
  private Supplier<List<Curve>> curveSource = List::of;
  private List<Curve> curves;

  Block(
      Kind kind,
      String label,
      String detail,
      AafObject object,
      long start,
      long length,
      Supplier<List<Lane>> laneSource) {
    this.kind = kind;
    this.label = label;
    this.detail = detail;
    this.object = object;
    this.start = start;
    this.length = length;
    this.laneSource = laneSource;
    expandable = laneSource != null;
    visibleStart = start;
    visibleEnd = start + length;
  }

  Block withCurves(Supplier<List<Curve>> source) {
    curveSource = source;
    return this;
  }

  void hideBefore(long position) {
    visibleStart = Math.clamp(position, start, visibleEnd);
  }

  void hideAfter(long position) {
    visibleEnd = Math.clamp(position, visibleStart, start + length);
  }

  public Kind kind() {
    return kind;
  }

  /** The block's own name: of the clip, the effect or the source. */
  public String label() {
    return label;
  }

  /** More about the block, such as the clip an effect is applied to. Empty when there is none. */
  public String detail() {
    return detail;
  }

  /** The object in the file that the block stands for. */
  public AafObject object() {
    return object;
  }

  public long start() {
    return start;
  }

  public long length() {
    return length;
  }

  /** Where the block starts being seen. A transition hides part of the clips it joins. */
  public long visibleStart() {
    return visibleStart;
  }

  /** Where the block stops being seen. */
  public long visibleEnd() {
    return visibleEnd;
  }

  public boolean expandable() {
    return expandable;
  }

  /** What the block is made of, worked out the first time it is asked for. */
  public List<Lane> lanes() {
    if (lanes == null) {
      lanes = expandable ? List.copyOf(laneSource.get()) : List.of();
    }
    return lanes;
  }

  /** The volume, pan and fades of the block, worked out the first time they are asked for. */
  public List<Curve> curves() {
    if (curves == null) {
      curves = curveSource.get();
    }
    return curves;
  }

  @Override
  public String toString() {
    return kind + " " + label + " @" + start + "+" + length;
  }
}
