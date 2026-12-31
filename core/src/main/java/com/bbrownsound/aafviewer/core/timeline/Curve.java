package com.bbrownsound.aafviewer.core.timeline;

import com.bbrownsound.aafviewer.core.AafObject;
import java.util.List;
import java.util.Locale;

/**
 * How a level goes up and down along a block. Positions are in the track's edit units, like those
 * of the block.
 *
 * @param source the object that holds the setting, such as a {@code VaryingValue}
 * @param points in time order, and never empty
 */
public record Curve(Kind kind, Shape shape, AafObject source, List<Point> points) {

  /** What is going up and down, and what its values mean. */
  public enum Kind {
    /** Values multiply the sound: 1 leaves it as it is, and 0 is silence. */
    VOLUME,
    /** Values go from 0, which is left, to 1, which is right. */
    PAN,
    /** How much there is of the clip that starts, from 0 to 1. */
    FADE_IN,
    /** How much there is of the clip that ends, from 1 to 0. */
    FADE_OUT
  }

  /** The way from one point to the next. */
  public enum Shape {
    /** The value stays until the next point. */
    STEPS,
    LINEAR,
    /** The value changes by the same ratio in the same time, which is a straight line in dB. */
    LOGARITHMIC,
    /** The power changes in a straight line. Only fades are known to use this. */
    POWER,
    /** Only the points are known. */
    UNKNOWN
  }

  /**
   * A value at a moment.
   *
   * @param object what holds the value, such as a {@code ControlPoint}
   */
  public record Point(double at, double value, AafObject object) {}

  boolean isFade() {
    return kind == Kind.FADE_IN || kind == Kind.FADE_OUT;
  }

  /** Whether the value is the same everywhere, because the file gives only one. */
  public boolean isFixed() {
    return points.size() == 1;
  }

  /**
   * The value at a position. Volume and pan keep their first and last value outside the points.
   *
   * @return NaN where the value is not known, or where there is no fade
   */
  public double valueAt(double at) {
    Point first = points.getFirst();
    Point last = points.getLast();
    if (at < first.at() || at > last.at()) {
      return isFade() ? Double.NaN : at < first.at() ? first.value() : last.value();
    }
    int after = indexAfter(at);
    Point from = points.get(after - 1);
    if (from.at() == at || after == points.size()) {
      return from.value();
    }
    Point to = points.get(after);
    double part = (at - from.at()) / (to.at() - from.at());
    double straight = from.value() + part * (to.value() - from.value());
    if (from.value() == to.value()) {
      return from.value();
    }
    return switch (shape) {
      case STEPS -> from.value();
      case LINEAR -> straight;
      case LOGARITHMIC ->
          from.value() > 0 && to.value() > 0
              ? from.value() * Math.pow(to.value() / from.value(), part)
              : Double.NaN;
      case POWER -> isFade() ? Math.sqrt(straight) : Double.NaN;
      case UNKNOWN -> Double.NaN;
    };
  }

  /** The index of the first point after a position, or the number of points. */
  public int indexAfter(double at) {
    int low = 0;
    int high = points.size();
    while (low < high) {
      int middle = (low + high) >>> 1;
      if (points.get(middle).at() <= at) {
        low = middle + 1;
      } else {
        high = middle;
      }
    }
    return low;
  }

  /** A value in the words that editors use, such as "Volume −6.0 dB" or "Pan 50% left". */
  public String describe(double value) {
    if (Double.isNaN(value)) {
      return switch (kind) {
        case VOLUME -> "Volume not known here";
        case PAN -> "Pan not known here";
        case FADE_IN -> "Fade in, shape not known";
        case FADE_OUT -> "Fade out, shape not known";
      };
    }
    return switch (kind) {
      case VOLUME -> "Volume " + decibels(value);
      case PAN -> "Pan " + side(value);
      case FADE_IN -> "Fade in " + percent(value);
      case FADE_OUT -> "Fade out " + percent(value);
    };
  }

  private static String decibels(double value) {
    if (value <= 0) {
      return "−∞ dB";
    }
    double db = 20 * Math.log10(value);
    String number = String.format(Locale.ROOT, "%.1f", Math.abs(db));
    return number.equals("0.0") ? "0 dB" : (db < 0 ? "−" : "+") + number + " dB";
  }

  private static String side(double value) {
    long part = Math.round(Math.abs(value - 0.5) * 200);
    return part == 0 ? "centre" : part + "% " + (value < 0.5 ? "left" : "right");
  }

  private static String percent(double value) {
    return Math.round(value * 100) + "%";
  }
}
