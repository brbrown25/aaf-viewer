package com.bbrownsound.aafviewer.core.timeline;

import com.bbrownsound.aafviewer.core.AafFile;
import com.bbrownsound.aafviewer.core.AafObject;
import com.bbrownsound.aafviewer.core.AafValue;
import com.bbrownsound.aafviewer.core.MobId;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;

/** Finds mobs by identifier, and picks the one that a person most likely wants to see first. */
public final class MobIndex {

  private final List<AafObject> mobs;
  private final Map<MobId, AafObject> byId = new HashMap<>();

  public MobIndex(AafFile file) {
    mobs = file.mobs();
    for (AafObject mob : mobs) {
      Values.mobId(mob, "MobID").ifPresent(id -> byId.putIfAbsent(id, mob));
    }
  }

  public List<AafObject> mobs() {
    return mobs;
  }

  Optional<AafObject> find(MobId id) {
    return Optional.ofNullable(byId.get(id));
  }

  /** The mob a source clip refers to, or empty when it is elsewhere or there is none. */
  public Optional<AafObject> sourceOf(AafObject sourceClip) {
    return Values.mobId(sourceClip, "SourceID").flatMap(this::find);
  }

  /**
   * Where a source clip's material comes from, starting with the mob it refers to and ending with
   * the original recording. Empty when the source is elsewhere or there is none.
   *
   * @param rate the edit rate of the track that the clip is on
   */
  public List<Source> sourcesOf(AafObject sourceClip, EditRate rate) {
    return SourceChain.of(sourceClip, rate, this).stream()
        .map(s -> new Source(s.mob(), SourceChain.timecodeAt(s.mob(), s.slot(), s.position())))
        .toList();
  }

  /**
   * One step on the way from a clip to its original recording.
   *
   * @param timecode where in the source the clip starts, or null when it has no timecode
   */
  public record Source(AafObject mob, Timecode timecode) {}

  /** The track a source clip refers to, or empty when the mob or the track is not in this file. */
  public Optional<AafObject> sourceSlotOf(AafObject sourceClip) {
    return sourceOf(sourceClip)
        .map(mob -> slot(mob, Values.integer(sourceClip, "SourceMobSlotID")));
  }

  /** What to call an object: its own name, or that of the clip or effect it uses. */
  public String name(AafObject object) {
    if (object.isA("Mob")) {
      return MobInfo.name(object);
    }
    if (object.isA("OperationGroup")) {
      return MobInfo.effectName(object);
    }
    return object
        .text("Name")
        .or(() -> object.text("SlotName"))
        .or(() -> sourceOf(object).map(MobInfo::name))
        .filter(n -> !n.isBlank())
        .orElse(object.className());
  }

  /**
   * The sequence the file is about: the one marked as top level or, failing that, the longest one
   * that no other sequence uses. A file without sequences gives its first mob that has tracks.
   */
  public Optional<AafObject> main() {
    List<AafObject> compositions = mobs.stream().filter(m -> m.isA("CompositionMob")).toList();
    Optional<AafObject> marked =
        compositions.stream()
            .filter(
                m -> m.value("UsageCode").map(v -> v.toString().endsWith("TopLevel")).orElse(false))
            .findFirst();
    if (marked.isPresent()) {
      return marked;
    }
    Set<MobId> used = new HashSet<>();
    compositions.forEach(m -> collectSources(m, used));
    Comparator<AafObject> byLength =
        Comparator.comparingDouble(m -> Timeline.of(m, this).endSeconds());
    return compositions.stream()
        .filter(m -> Values.mobId(m, "MobID").map(id -> !used.contains(id)).orElse(true))
        .max(byLength)
        .or(() -> compositions.stream().max(byLength))
        .or(() -> mobs.stream().filter(m -> !m.children("Slots").isEmpty()).findFirst());
  }

  static AafObject slot(AafObject mob, OptionalLong slotId) {
    return mob.children("Slots").stream()
        .filter(s -> slotId.isPresent() && Values.integer(s, "SlotID").equals(slotId))
        .findFirst()
        .orElse(null);
  }

  private static void collectSources(AafObject object, Set<MobId> used) {
    if (object.value("SourceID").orElse(null) instanceof AafValue.MobIdValue id) {
      used.add(id.id());
    }
    object.properties().forEach(p -> p.children().forEach(c -> collectSources(c, used)));
  }
}
