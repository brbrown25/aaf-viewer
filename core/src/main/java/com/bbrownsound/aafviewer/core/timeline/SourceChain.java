package com.bbrownsound.aafviewer.core.timeline;

import com.bbrownsound.aafviewer.core.AafObject;
import com.bbrownsound.aafviewer.core.MobId;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Follows a source clip back to where its material came from: usually from the clip in the bin, to
 * the media file, to the tape.
 */
public final class SourceChain {

  /**
   * One step of the chain.
   *
   * @param slot the track the clip uses, or null when the mob does not have it
   * @param position where in that track the clip starts, in the track's edit units
   * @param seconds the same without rounding to a whole edit unit, which matters for sound
   */
  public record Step(AafObject mob, AafObject slot, long position, double seconds) {

    String name() {
      return MobInfo.name(mob);
    }

    /** The timecode where the clip starts, or null when the mob has none. */
    public Timecode timecode() {
      return timecodeAt(mob, slot, position);
    }

    /** The file name, or the timecode, that finds the material again. */
    String detail() {
      Timecode timecode = timecode();
      return MobInfo.fileName(mob).orElse(timecode == null ? "" : timecode.toString());
    }
  }

  private SourceChain() {}

  /** Every step from a source clip back to where it was recorded, nearest first. */
  public static List<Step> of(AafObject sourceClip, EditRate rate, MobIndex mobs) {
    List<Step> steps = new ArrayList<>();
    Set<MobId> visited = new HashSet<>();
    AafObject clip = sourceClip;
    EditRate clipRate = rate;
    long offset = 0;
    double exactOffset = 0;
    while (clip != null) {
      Optional<MobId> id = Values.mobId(clip, "SourceID");
      AafObject mob = id.flatMap(mobs::find).orElse(null);
      // A damaged file can have mobs that refer to each other in a circle.
      if (mob == null || !visited.add(id.get())) {
        break;
      }
      long start = Values.integer(clip, "StartTime").orElse(0) + offset;
      AafObject slot = MobIndex.slot(mob, Values.integer(clip, "SourceMobSlotID"));
      EditRate slotRate = slot == null ? clipRate : EditRate.of(slot);
      long origin = slot == null ? 0 : Values.integer(slot, "Origin").orElse(0);
      long position = clipRate.convert(start, slotRate) + origin;
      double seconds = clipRate.seconds(start - offset) + exactOffset + slotRate.seconds(origin);
      steps.add(new Step(mob, slot, position, seconds));
      Found found = slot == null ? null : find(Values.firstChild(slot, "Segment"), position);
      clip = found == null ? null : found.component();
      offset = found == null ? 0 : found.offset();
      exactOffset = seconds - slotRate.seconds(position - offset);
      clipRate = slotRate;
    }
    return steps;
  }

  /** The timecode that a mob's timecode track has at a position in another of its tracks. */
  static Timecode timecodeAt(AafObject mob, AafObject slot, long position) {
    EditRate rate = slot == null ? EditRate.ONE : EditRate.of(slot);
    for (AafObject candidate : mob.children("Slots")) {
      Found found =
          find(
              Values.firstChild(candidate, "Segment"),
              rate.convert(position, EditRate.of(candidate)));
      if (found != null && found.component().isA("Timecode")) {
        Timecode start = Timecode.of(found.component());
        return start == null ? null : start.plus(found.offset());
      }
    }
    return null;
  }

  private record Found(AafObject component, long offset) {}

  /** The source clip or timecode at a position, looking through whatever surrounds it. */
  private static Found find(AafObject segment, long position) {
    AafObject current = segment;
    long offset = position;
    while (current != null) {
      if (current.isA("SourceClip") || current.isA("Timecode")) {
        return new Found(current, offset);
      }
      if (current.isA("Sequence")) {
        AafObject match = null;
        long at = 0;
        long matchStart = 0;
        for (AafObject component : current.children("Components")) {
          long length = Values.length(component);
          if (component.isA("Transition")) {
            at -= length;
            continue;
          }
          if (match == null || offset >= at) {
            match = component;
            matchStart = at;
          }
          at += length;
        }
        current = match;
        offset -= matchStart;
      } else {
        current = inside(current);
      }
    }
    return null;
  }

  /** The part of a segment that its material mainly comes from. */
  private static AafObject inside(AafObject segment) {
    for (String property : List.of("InputSegments", "Choices", "Selected", "InputSegment")) {
      AafObject first = Values.firstChild(segment, property);
      if (first != null) {
        return first;
      }
    }
    // The last layer of a nested scope is the one that is seen or heard.
    List<AafObject> layers = segment.isA("NestedScope") ? segment.children("Slots") : List.of();
    return layers.isEmpty() ? null : layers.getLast();
  }
}
