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
