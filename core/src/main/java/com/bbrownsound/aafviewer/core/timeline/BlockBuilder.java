package com.bbrownsound.aafviewer.core.timeline;

import com.bbrownsound.aafviewer.core.AafObject;
import com.bbrownsound.aafviewer.core.MobId;
import com.bbrownsound.aafviewer.core.timeline.Block.Kind;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

/** Makes the blocks for the segments of one track. */
final class BlockBuilder {

  /** How many layers of effects to look through for the name of the clip inside. */
  private static final int NAME_DEPTH = 40;

  private final MobIndex mobs;
  private final EditRate rate;

  BlockBuilder(MobIndex mobs, EditRate rate) {
    this.mobs = mobs;
    this.rate = rate;
  }

  /** A row for a segment: all its parts if it is a sequence, otherwise just itself. */
  Lane lane(String name, AafObject segment, long start) {
    if (!segment.isA("Sequence")) {
      return new Lane(name, List.of(block(segment, start)));
    }
    List<Block> blocks = new ArrayList<>();
    long at = start;
    Block transition = null;
    AafObject before = null;
    List<AafObject> components = segment.children("Components");
    for (int i = 0; i < components.size(); i++) {
      AafObject component = components.get(i);
      if (component.isA("Event")) {
        blocks.add(block(component, start + Values.integer(component, "Position").orElse(0)));
        continue;
      }
      if (component.isA("Transition")) {
        // A transition overlaps the end of what comes before it and the start of what comes after.
        at -= Values.length(component);
        long from = at;
        AafObject previous = before;
        AafObject next = i + 1 < components.size() ? components.get(i + 1) : null;
        transition =
            block(component, at)
                .withCurves(() -> CurveReader.ofTransition(component, previous, next, from));
        long cut = cut(transition);
        blocks.forEach(b -> b.hideAfter(cut));
        blocks.add(transition);
        continue;
      }
      Block block = block(component, at);
      if (transition != null) {
        block.hideBefore(cut(transition));
        transition = null;
      }
      blocks.add(block);
      before = component;
      at += block.length();
    }
    return new Lane(name, List.copyOf(blocks));
  }

  private static long cut(Block transition) {
    long point = Values.integer(transition.object(), "CutPoint").orElse(transition.length() / 2);
    return transition.start() + Math.clamp(point, 0, transition.length());
  }

  private Block block(AafObject segment, long start) {
    if (segment.isA("SourceClip")) {
      return clip(segment, start)
          .withCurves(() -> CurveReader.ofClip(segment, start, Values.length(segment)));
    }
    if (segment.isA("Filler")) {
      return make(Kind.GAP, "", "", segment, start, null);
    }
    if (segment.isA("OperationGroup")) {
      return make(
              Kind.EFFECT,
              Values.effectName(segment),
              clipName(segment, NAME_DEPTH),
              segment,
              start,
              effectLanes(segment, start))
          .withCurves(() -> CurveReader.ofEffect(segment, start, Values.length(segment)));
    }
    if (segment.isA("Transition")) {
      AafObject effect = Values.firstChild(segment, "OperationGroup");
      return make(
          Kind.TRANSITION,
          effect == null ? "Transition" : Values.effectName(effect),
          "",
          segment,
          start,
          effect == null ? null : effectLanes(effect, start));
    }
    if (segment.isA("NestedScope")) {
      List<AafObject> layers = segment.children("Slots");
      return make(
          Kind.LAYERS,
          count(layers.size(), "layer"),
          "",
          segment,
          start,
          numbered("Layer", layers, start, true));
    }
    if (segment.isA("Sequence")) {
      return make(
          Kind.OTHER,
          "Sequence",
          clipName(segment, NAME_DEPTH),
          segment,
          start,
          () -> List.of(lane("", segment, start)));
    }
    return special(segment, start);
  }

  private Block special(AafObject segment, long start) {
    if (segment.isA("ScopeReference")) {
      long slots = Values.integer(segment, "RelativeSlot").orElse(1);
      String label = slots == 1 ? "Layer below" : slots + " layers below";
      return make(Kind.LAYER_REFERENCE, label, "", segment, start, null);
    }
    if (segment.isA("EssenceGroup")) {
      List<AafObject> choices = segment.children("Choices");
      return make(
          Kind.CHOICE,
          clipName(segment, NAME_DEPTH),
          count(choices.size(), "version"),
          segment,
          start,
          numbered("Version", choices, start, false));
    }
    if (segment.isA("Selector")) {
      List<AafObject> alternates = segment.children("Alternates");
      Supplier<List<Lane>> lanes =
          () -> {
            List<Lane> all = new ArrayList<>();
            segment.children("Selected").forEach(s -> all.add(lane("Selected", s, start)));
            all.addAll(numbered("Alternate", alternates, start, false).get());
            return all;
          };
      return make(
          Kind.CHOICE,
          clipName(segment, NAME_DEPTH),
          count(alternates.size(), "alternate"),
          segment,
          start,
          lanes);
    }
    if (segment.isA("Timecode")) {
      Timecode timecode = Timecode.of(segment);
      String rateName =
          timecode == null ? "" : timecode.fps() + " fps" + (timecode.drop() ? " drop-frame" : "");
      String label = timecode == null ? "Timecode" : timecode.toString();
      return make(Kind.TIMECODE, label, rateName, segment, start, null);
    }
    if (segment.isA("Event")) {
      String comment = segment.text("Comment").filter(c -> !c.isBlank()).orElse("Marker");
      return make(Kind.MARKER, comment, "", segment, start, null);
    }
    AafObject input = Values.firstChild(segment, "InputSegment");
    return make(
        Kind.OTHER,
        segment.className(),
        clipName(segment, NAME_DEPTH),
        segment,
        start,
        input == null ? null : () -> List.of(lane("Input", input, start)));
  }

  private Block clip(AafObject clip, long start) {
    Optional<MobId> id = Values.mobId(clip, "SourceID").filter(i -> !i.isZero());
    if (id.isEmpty()) {
      return make(Kind.CLIP, "Original recording", "", clip, start, null);
    }
    if (mobs.find(id.get()).isEmpty()) {
      return make(Kind.CLIP, "Source not in this file", "", clip, start, null);
    }
    long length = Values.length(clip);
    Supplier<List<Lane>> sources =
        () ->
            SourceChain.of(clip, rate, mobs).stream()
                .map(step ->
                    new Lane(
                        MobInfo.role(step.mob()),
                        List.of(
                            new Block(
                                Kind.SOURCE,
                                step.name(),
                                step.detail().equals(step.name()) ? "" : step.detail(),
                                step.mob(),
                                start,
                                length,
                                null))))
                .toList();
    return make(Kind.CLIP, sourceName(clip), "", clip, start, sources);
  }

  /** The nearest name on the way to the source, because some applications name only the file. */
  private String sourceName(AafObject clip) {
    return SourceChain.of(clip, rate, mobs).stream()
        .map(SourceChain.Step::name)
        .filter(n -> !n.equals(MobInfo.NO_NAME))
        .findFirst()
        .orElse(MobInfo.NO_NAME);
  }

  private Supplier<List<Lane>> effectLanes(AafObject effect, long start) {
    List<AafObject> inputs = effect.children("InputSegments");
    List<AafObject> rendered = effect.children("Rendering");
    if (inputs.isEmpty() && rendered.isEmpty()) {
      return null;
    }
    return () -> {
      List<Lane> lanes = new ArrayList<>(numbered("Input", inputs, start, false).get());
      rendered.forEach(r -> lanes.add(lane("Rendered result", r, start)));
      return lanes;
    };
  }

  private Supplier<List<Lane>> numbered(
      String name, List<AafObject> segments, long start, boolean lastOnTop) {
    return () -> {
      List<Lane> lanes = new ArrayList<>();
      for (int i = 0; i < segments.size(); i++) {
        lanes.add(lane(segments.size() == 1 ? name : name + " " + (i + 1), segments.get(i), start));
      }
      return lastOnTop ? lanes.reversed() : lanes;
    };
  }

  /** The name of the first clip inside a segment, or an empty text. */
  private String clipName(AafObject segment, int depth) {
    if (segment.isA("SourceClip")) {
      return Values.mobId(segment, "SourceID").flatMap(mobs::find).isPresent()
          ? sourceName(segment)
          : "";
    }
    if (depth == 0) {
      return "";
    }
    for (String property :
        List.of("Components", "InputSegments", "Selected", "Choices", "Slots", "InputSegment")) {
      for (AafObject child : segment.children(property)) {
        String name = clipName(child, depth - 1);
        if (!name.isEmpty()) {
          return name;
        }
      }
    }
    return "";
  }

  private static Block make(
      Kind kind,
      String label,
      String detail,
      AafObject object,
      long start,
      Supplier<List<Lane>> lanes) {
    return new Block(kind, label, detail, object, start, Values.length(object), lanes);
  }

  private static String count(int number, String noun) {
    return number + " " + noun + (number == 1 ? "" : "s");
  }
}
