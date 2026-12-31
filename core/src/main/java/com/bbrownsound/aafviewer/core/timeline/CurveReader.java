package com.bbrownsound.aafviewer.core.timeline;

import com.bbrownsound.aafviewer.core.AafObject;
import com.bbrownsound.aafviewer.core.AafValue;
import com.bbrownsound.aafviewer.core.timeline.Curve.Kind;
import com.bbrownsound.aafviewer.core.timeline.Curve.Point;
import com.bbrownsound.aafviewer.core.timeline.Curve.Shape;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Finds the volume, pan and fades that a file stores with its effects and clips.
 *
 * <p>Applications give effects and settings different names, or none, so they are recognised by
 * identifier. The identifiers are from the AAF SDK (AAFParameterDefs.h, AAFOperationDefs.h and
 * AAFInterpolatorDefs.h). What the values mean is from the AAF Edit Protocol, and agrees with
 * exports of known projects from Pro Tools, Media Composer, Premiere Pro and Resolve. Settings that
 * are not listed here are left out, because a wrong line is worse than none.
 */
final class CurveReader {

  private static final String AMPLITUDE = "e4962321-2267-11d3-8a4c-0050040ef7d2";
  private static final String PAN = "e4962322-2267-11d3-8a4c-0050040ef7d2";
  private static final String LEVEL = "e4962320-2267-11d3-8a4c-0050040ef7d2";

  /** AvidControlClipRatio: the volume that was drawn on a clip, next to the clip's own gain. */
  private static final String AVID_CLIP_VOLUME = "47c00f7d-fb55-11d3-9ff7-0004ac969f50";

  /** Media Composer says linear for every dissolve, and puts the real shape here. */
  private static final String AVID_CURVE_TYPE = "8134fc48-3bd6-4904-9520-7a6360cc7127";

  private static final long AVID_EQUAL_POWER = 1;

  /** Dissolves of picture, of one sound channel and of two. */
  private static final Set<String> DISSOLVES =
      Set.of(
          "0c3bea40-fc05-11d2-8a29-0050040ef7d2",
          "0c3bea41-fc05-11d2-8a29-0050040ef7d2",
          "0c3bea42-fc05-11d2-8a29-0050040ef7d2");

  private static final Map<String, Shape> SHAPES =
      Map.of(
          "5b6c85a4-0ede-11d3-80a9-006008143e6f", Shape.LINEAR,
          "5b6c85a5-0ede-11d3-80a9-006008143e6f", Shape.STEPS,
          "15829ec3-1f24-458a-960d-c65bb23c2aa1", Shape.LOGARITHMIC,
          "c09153f7-bd18-4e5a-ad09-cbdd654fa001", Shape.POWER);

  private CurveReader() {}

  /** The volume and pan of an effect, over its whole length. */
  static List<Curve> ofEffect(AafObject effect, long start, long length) {
    List<Curve> curves = new ArrayList<>();
    for (AafObject parameter : effect.children("Parameters")) {
      Kind kind =
          switch (definition(parameter)) {
            case AMPLITUDE, AVID_CLIP_VOLUME -> Kind.VOLUME;
            case PAN -> Kind.PAN;
            default -> null;
          };
      List<Point> points = kind == null ? List.of() : points(parameter, start, length);
      double most = kind == Kind.PAN ? 1 : Double.MAX_VALUE;
      if (!points.isEmpty() && points.stream().allMatch(p -> p.value() <= most)) {
        curves.add(new Curve(kind, shape(parameter), parameter, points));
      }
    }
    return List.copyOf(curves);
  }

  /** The fades that are stored with a clip itself. */
  static List<Curve> ofClip(AafObject clip, long start, long length) {
    List<Curve> curves = new ArrayList<>();
    long in = Math.min(length, Values.integer(clip, "FadeInLength").orElse(0));
    Shape inShape = clipFade(clip, "FadeInType");
    if (in > 0 && inShape != null) {
      curves.add(fade(Kind.FADE_IN, inShape, clip, start, in));
    }
    long out = Math.min(length, Values.integer(clip, "FadeOutLength").orElse(0));
    Shape outShape = clipFade(clip, "FadeOutType");
    if (out > 0 && outShape != null) {
      curves.add(fade(Kind.FADE_OUT, outShape, clip, start + length - out, out));
    }
    return List.copyOf(curves);
  }

  private static Shape clipFade(AafObject clip, String property) {
    String type =
        clip.value(property).orElse(null) instanceof AafValue.EnumValue e ? e.name() : null;
    return switch (type) {
      case null -> Shape.UNKNOWN;
      case "FadeNone" -> null;
      case "FadeLinearAmp" -> Shape.LINEAR;
      case "FadeLinearPower" -> Shape.POWER;
      default -> Shape.UNKNOWN;
    };
  }

  /**
   * The fades of a dissolve. Next to a gap only one clip fades, and otherwise one goes out while
   * the other comes in.
   *
   * @param before what comes before the transition, or null
   * @param after what comes after it, or null
   */
  static List<Curve> ofTransition(
      AafObject transition, AafObject before, AafObject after, long start) {
    AafObject effect = Values.firstChild(transition, "OperationGroup");
    long length = Values.length(transition);
    if (effect == null || length == 0 || !DISSOLVES.contains(operation(effect))) {
      return List.of();
    }
    Shape shape = Shape.LINEAR;
    AafObject source = effect;
    List<Point> levels = List.of();
    for (AafObject parameter : effect.children("Parameters")) {
      String definition = definition(parameter);
      if (definition.equals(LEVEL)) {
        source = parameter;
        shape = shape(parameter);
        levels = points(parameter, start, length);
      }
    }
    for (AafObject parameter : effect.children("Parameters")) {
      if (definition(parameter).equals(AVID_CURVE_TYPE)
          && Values.integer(parameter, "Value").orElse(0) == AVID_EQUAL_POWER) {
        shape = Shape.POWER;
      }
    }
    List<Curve> curves = new ArrayList<>();
    if (isSomething(before)) {
      curves.add(fade(Kind.FADE_OUT, shape, source, start, length, levels));
    }
    if (isSomething(after)) {
      curves.add(fade(Kind.FADE_IN, shape, source, start, length, levels));
    }
    return List.copyOf(curves);
  }

  private static boolean isSomething(AafObject segment) {
    return segment != null && !segment.isA("Filler");
  }

  private static Curve fade(Kind kind, Shape shape, AafObject source, long start, long length) {
    return fade(kind, shape, source, start, length, List.of());
  }

  /** A fade from nothing to all, unless there are levels that say something else. */
  private static Curve fade(
      Kind kind, Shape shape, AafObject source, long start, long length, List<Point> levels) {
    // Premiere Pro stores a level of 0 at both ends, which would be no dissolve at all.
    boolean useful =
        levels.stream().allMatch(p -> p.value() <= 1)
            && levels.stream().mapToDouble(Point::value).distinct().count() > 1;
    List<Point> in =
        useful
            ? levels
            : List.of(new Point(start, 0, source), new Point((double) start + length, 1, source));
    List<Point> points =
        kind == Kind.FADE_IN
            ? in
            : in.stream().map(p -> new Point(p.at(), 1 - p.value(), p.object())).toList();
    // How a logarithmic fade starts from nothing is up to the application.
    return new Curve(kind, shape == Shape.LOGARITHMIC ? Shape.UNKNOWN : shape, source, points);
  }

  /**
   * The values of a setting. The time of a control point is a part of the effect's length.
   *
   * @return nothing when any value is missing or cannot be a level
   */
  private static List<Point> points(AafObject parameter, long start, long length) {
    List<Point> points = new ArrayList<>();
    if (parameter.isA("ConstantValue")) {
      points.add(new Point(start, fraction(parameter, "Value"), parameter));
    }
    for (AafObject point : parameter.children("PointList")) {
      double time = fraction(point, "Time");
      points.add(
          new Point(
              time <= 1 ? start + time * length : Double.NaN, fraction(point, "Value"), point));
    }
    if (points.stream().anyMatch(p -> Double.isNaN(p.at()) || Double.isNaN(p.value()))) {
      return List.of();
    }
    // Media Composer does not always store them in order.
    points.sort(Comparator.comparingDouble(Point::at));
    return List.copyOf(points);
  }

  /** A fraction that is not negative, or NaN. */
  private static double fraction(AafObject object, String property) {
    double value =
        object.value(property).orElse(null) instanceof AafValue.RationalValue r
            ? r.toDouble()
            : Double.NaN;
    return value >= 0 ? value : Double.NaN;
  }

  private static Shape shape(AafObject parameter) {
    if (parameter.isA("ConstantValue")) {
      return Shape.STEPS;
    }
    return reference(parameter, "Interpolation")
        .map(id -> SHAPES.getOrDefault(id, Shape.UNKNOWN))
        .orElse(Shape.UNKNOWN);
  }

  private static String definition(AafObject parameter) {
    return parameter.value("Definition").orElse(null) instanceof AafValue.AuidValue id
        ? id.id().toString()
        : "";
  }

  private static String operation(AafObject effect) {
    return reference(effect, "OperationDefinition")
        .or(() -> reference(effect, "Operation"))
        .orElse("");
  }

  private static Optional<String> reference(AafObject object, String property) {
    return object.value(property).orElse(null) instanceof AafValue.References references
        ? references.targets().stream().findFirst().map(AafValue.Reference::key)
        : Optional.empty();
  }
}
