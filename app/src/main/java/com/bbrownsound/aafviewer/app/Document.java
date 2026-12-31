package com.bbrownsound.aafviewer.app;

import com.bbrownsound.aafviewer.core.AafFile;
import com.bbrownsound.aafviewer.core.AafObject;
import com.bbrownsound.aafviewer.core.audio.Sounds;
import com.bbrownsound.aafviewer.core.check.Check;
import com.bbrownsound.aafviewer.core.graph.Connections;
import com.bbrownsound.aafviewer.core.timeline.MobIndex;
import com.bbrownsound.aafviewer.core.timeline.Timeline;
import java.io.IOException;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/** An open file, with the timelines worked out so far. */
final class Document implements AutoCloseable {

  private final AafFile file;
  private final Path path;
  private final String title;
  private final MobIndex mobs;
  private final Optional<AafObject> main;
  private final Connections connections;
  private final Map<AafObject, Timeline> timelines = new HashMap<>();
  private final Sounds sounds;
  private Check check;

  private Document(AafFile file, Path path, String title) {
    this.file = file;
    this.path = path;
    this.title = title;
    mobs = new MobIndex(file);
    main = mobs.main();
    connections = new Connections(mobs);
    sounds = new Sounds(file, mobs);
  }

  static Document open(Path path, String title) throws IOException {
    AafFile file = AafFile.open(path);
    try {
      return new Document(file, path, title);
    } catch (RuntimeException e) {
      file.close();
      throw e;
    }
  }

  AafFile file() {
    return file;
  }

  /** Where the file is. */
  Path path() {
    return path;
  }

  String title() {
    return title;
  }

  MobIndex mobs() {
    return mobs;
  }

  Connections connections() {
    return connections;
  }

  /** The mob to show first, or empty when none has tracks. */
  Optional<AafObject> main() {
    return main;
  }

  /** What to call an object: its own name, or that of the clip or effect it uses. */
  String name(AafObject object) {
    return mobs.name(object);
  }

  /** The timeline of a mob. It is made once, so that its blocks stay the same objects. */
  Timeline timeline(AafObject mob) {
    return timelines.computeIfAbsent(mob, m -> Timeline.of(m, mobs));
  }

  /** The sound of the clips. */
  Sounds sounds() {
    return sounds;
  }

  /** What the checks found. They run the first time someone asks. */
  Check check() {
    if (check == null) {
      check = Check.of(file, mobs);
    }
    return check;
  }

  @Override
  public void close() throws IOException {
    // First, so that nothing is still reading when the file closes.
    sounds.close();
    file.close();
  }
}
