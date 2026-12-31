package com.bbrownsound.aafviewer.core.timeline;

import com.bbrownsound.aafviewer.core.AafObject;
import com.bbrownsound.aafviewer.core.MobId;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;

/**
 * Where the material of a clip was first recorded, as far back as the file says.
 *
 * @param source identifies the track of the tape or file that the material comes from
 * @param seconds where in that track the clip starts
 */
public record Origin(String source, double seconds) {

  /** Follows a source clip back. The result is empty when the clip has no source. */
  public static Optional<Origin> of(AafObject sourceClip, EditRate rate, MobIndex mobs) {
    Optional<MobId> id = Values.mobId(sourceClip, "SourceID").filter(i -> !i.isZero());
    if (id.isEmpty()) {
      return Optional.empty();
    }
    double start = rate.seconds(Values.integer(sourceClip, "StartTime").orElse(0));
    List<SourceChain.Step> steps = SourceChain.of(sourceClip, rate, mobs);
    if (steps.isEmpty()) {
      return Optional.of(
          new Origin(name(id.get(), Values.integer(sourceClip, "SourceMobSlotID")), start));
    }
    SourceChain.Step last = steps.getLast();
    MobId lastId = Values.mobId(last.mob(), "MobID").orElse(id.get());
    if (last.slot() == null) {
      return Optional.of(new Origin(name(lastId, OptionalLong.empty()), start));
    }
    // The chain rounds down to the units of the last track, which are longer than a sample. The
    // distance between the two is a whole number of those units, so that gives the exact place.
    EditRate lastRate = EditRate.of(last.slot());
    double unit = lastRate.seconds(1);
    double distance = Math.ceil((lastRate.seconds(last.position()) - start) / unit - 1e-4) * unit;
    return Optional.of(
        new Origin(name(lastId, Values.integer(last.slot(), "SlotID")), start + distance));
  }

  private static String name(MobId mob, OptionalLong slot) {
    return mob + (slot.isPresent() ? "/" + slot.getAsLong() : "");
  }
}
