package com.bbrownsound.aafviewer.core.check;

import com.bbrownsound.aafviewer.core.AafFile;
import com.bbrownsound.aafviewer.core.AafObject;
import com.bbrownsound.aafviewer.core.timeline.EditRate;
import com.bbrownsound.aafviewer.core.timeline.MobIndex;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.function.Consumer;

/** What the rules look at, collected once for all of them. */
final class Project {

  /**
   * A clip on a track of a sequence.
   *
   * @param rate the edit rate of the track
   */
  record Clip(AafObject object, AafObject sequence, EditRate rate) {}

  private final AafFile file;
  private final MobIndex mobs;
  private final List<AafObject> objects = new ArrayList<>();
  private final List<AafObject> sequences;
  private final List<Clip> clips = new ArrayList<>();

  Project(AafFile file, MobIndex mobs) {
    this.file = file;
    this.mobs = mobs;
    walk(file.header(), objects::add);
    sequences = mobs.mobs().stream().filter(m -> m.isA("CompositionMob")).toList();
    for (AafObject sequence : sequences) {
      for (AafObject slot : sequence.children("Slots")) {
        EditRate rate = EditRate.of(slot);
        walk(
            slot,
            o -> {
              if (o.isA("SourceClip")) {
                clips.add(new Clip(o, sequence, rate));
              }
            });
      }
    }
  }

  /** Visits an object and everything inside it, in file order. */
  static void walk(AafObject top, Consumer<AafObject> visitor) {
    Deque<AafObject> waiting = new ArrayDeque<>();
    waiting.push(top);
    while (!waiting.isEmpty()) {
      AafObject object = waiting.pop();
      visitor.accept(object);
      List<AafObject> inside =
          object.properties().stream().flatMap(p -> p.children().stream()).toList();
      inside.reversed().forEach(waiting::push);
    }
  }

  AafFile file() {
    return file;
  }

  MobIndex mobs() {
    return mobs;
  }

  /** Everything except the file's own description of classes and types. */
  List<AafObject> objects() {
    return objects;
  }

  List<AafObject> sequences() {
    return sequences;
  }

  List<Clip> clips() {
    return clips;
  }
}
