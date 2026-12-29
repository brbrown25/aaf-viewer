package com.bbrownsound.aafviewer.app;

import com.bbrownsound.aafviewer.core.AafFile;
import com.bbrownsound.aafviewer.core.AafObject;
import com.bbrownsound.aafviewer.core.timeline.MobIndex;
import com.bbrownsound.aafviewer.core.timeline.MobInfo;
import com.bbrownsound.aafviewer.core.timeline.Timeline;
import java.io.IOException;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/** An open file, with the timelines worked out so far. */
final class Document implements AutoCloseable {

  private final AafFile file;
  private final String title;
  private final MobIndex mobs;
  private final Optional<AafObject> main;
  private final Map<AafObject, Timeline> timelines = new HashMap<>();

  private Document(AafFile file, String title) {
    this.file = file;
    this.title = title;
    mobs = new MobIndex(file);
    main = mobs.main();
  }

  static Document open(Path path, String title) throws IOException {
    AafFile file = AafFile.open(path);
    try {
      return new Document(file, title);
    } catch (RuntimeException e) {
      file.close();
      throw e;
    }
  }

  AafFile file() {
    return file;
  }

  String title() {
    return title;
  }

  MobIndex mobs() {
    return mobs;
  }

  /** The mob to show first, or empty when none has tracks. */
  Optional<AafObject> main() {
    return main;
  }

  /** What to call an object: its own name, or that of the clip or effect it uses. */
  String name(AafObject object) {
    if (object.isA("Mob")) {
      return MobInfo.name(object);
    }
    if (object.isA("OperationGroup")) {
      return MobInfo.effectName(object);
    }
    return object
        .text("Name")
        .or(() -> object.text("SlotName"))
        .or(() -> mobs.sourceOf(object).map(MobInfo::name))
        .orElse(object.className());
  }

  /** The timeline of a mob. It is made once, so that its blocks stay the same objects. */
  Timeline timeline(AafObject mob) {
    return timelines.computeIfAbsent(mob, m -> Timeline.of(m, mobs));
  }

  @Override
  public void close() throws IOException {
    file.close();
  }
}
