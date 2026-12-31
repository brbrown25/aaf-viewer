package com.bbrownsound.aafviewer.core.audio;

import com.bbrownsound.aafviewer.core.AafFile;
import com.bbrownsound.aafviewer.core.AafObject;
import com.bbrownsound.aafviewer.core.AafValue;
import com.bbrownsound.aafviewer.core.MobId;
import com.bbrownsound.aafviewer.core.timeline.EditRate;
import com.bbrownsound.aafviewer.core.timeline.MobIndex;
import com.bbrownsound.aafviewer.core.timeline.SourceChain;
import com.bbrownsound.aafviewer.core.timeline.Values;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Finds the sound of clips in a file. It never opens the files that an AAF file points at.
 *
 * <p>Ask for clips from one thread. What it returns can be read from any.
 */
public final class Sounds implements AutoCloseable {

  /** Something that reads from the file. */
  interface Reading<T> {
    T run() throws IOException;
  }

  private final MobIndex mobs;
  private final Map<MobId, AafObject> included = new HashMap<>();
  private final Map<AafObject, Optional<ClipSound>> clips = new IdentityHashMap<>();
  private final Map<AafObject, Object> opened = new IdentityHashMap<>();
  private final Object lock = new Object();
  private boolean closed;

  /** Looks for the media in a file. */
  public Sounds(AafFile file, MobIndex mobs) {
    this.mobs = mobs;
    file.header().children("Content").stream()
        .flatMap(c -> c.children("EssenceData").stream())
        .forEach(e -> Values.mobId(e, "MobID").ifPresent(id -> included.putIfAbsent(id, e)));
  }

  /** The sound of a source clip, or empty when it has none or the file does not say. */
  public Optional<ClipSound> of(AafObject clip) {
    if (!clip.isA("SourceClip")
        || !Values.definitionName(clip, "DataDefinition").orElse("").contains("Sound")) {
      return Optional.empty();
    }
    return clips.computeIfAbsent(clip, this::find);
  }

  private Optional<ClipSound> find(AafObject clip) {
    AafObject slot = clip;
    while (slot != null && !slot.isA("MobSlot")) {
      slot = slot.parent();
    }
    if (slot == null) {
      return Optional.empty();
    }
    EditRate rate = EditRate.of(slot);
    for (SourceChain.Step step : SourceChain.of(clip, rate, mobs)) {
      AafObject descriptor = Values.firstChild(step.mob(), "EssenceDescription");
      if (descriptor == null) {
        continue;
      }
      AafObject media = Values.mobId(step.mob(), "MobID").map(included::get).orElse(null);
      if (media != null) {
        return Optional.of(
            used(media, descriptor, step.seconds(), rate.seconds(Values.length(clip))));
      }
      if (descriptor.isA("FileDescriptor")) {
        return Optional.of(ClipSound.linked(describe(descriptor)));
      }
    }
    return Optional.empty();
  }

  private ClipSound used(AafObject media, AafObject descriptor, double from, double seconds) {
    Object result = opened.computeIfAbsent(media, m -> open(m, descriptor));
    if (!(result instanceof Sound sound)) {
      return ClipSound.unplayable(describe(descriptor), (String) result);
    }
    int rate = sound.format().sampleRate();
    long start = Math.clamp(Math.round(from * rate), 0, sound.frames());
    long frames = Math.min(sound.frames() - start, Math.round(seconds * rate));
    String format = sound.format().describe();
    return frames <= 0
        ? ClipSound.unplayable(format, "the part that the clip uses is not in the media")
        : new ClipSound(ClipSound.State.PLAYABLE, format, "", sound, start, frames);
  }

  /** The sound, or a text that says why it cannot be played. */
  private Object open(AafObject media, AafObject descriptor) {
    if (!(media.value("Data").orElse(null) instanceof AafValue.StreamValue stream)) {
      return "its data is missing";
    }
    if (stream.size() == 0) {
      return "it is empty";
    }
    try {
      return new Sound(stream, descriptor, this);
    } catch (UnplayableException e) {
      return e.getMessage();
    } catch (IOException e) {
      return "it is damaged";
    }
  }

  /** What the file says about media, without opening it. Empty when that is too little. */
  private static String describe(AafObject descriptor) {
    try {
      if (descriptor.isA("SoundDescriptor")) {
        return SoundHeader.described(descriptor).describe();
      }
      byte[] summary = bytes(descriptor);
      return SoundHeader.read(new ByteArrayInputStream(summary), summary.length, descriptor)
          .format()
          .describe();
    } catch (IOException e) {
      return "";
    }
  }

  /** The copy of the media's header that some descriptors keep. */
  private static byte[] bytes(AafObject descriptor) {
    ByteArrayOutputStream copy = new ByteArrayOutputStream();
    if (descriptor.value("Summary").orElse(null) instanceof AafValue.ListValue list) {
      for (AafValue item : list.items()) {
        copy.write(item instanceof AafValue.IntegerValue number ? (int) number.value() : 0);
      }
    }
    return copy.toByteArray();
  }

  /** Reads while nothing else does, and never after the file is closed. */
  <T> T locked(Reading<T> reading) throws IOException {
    synchronized (lock) {
      if (closed) {
        throw new IOException("The file is closed.");
      }
      try {
        return reading.run();
      } catch (RuntimeException e) {
        // The container reports some kinds of damage this way.
        throw new IOException("The media is damaged.", e);
      }
    }
  }

  /** Stops all reading, so that the file can be closed. */
  @Override
  public void close() {
    synchronized (lock) {
      closed = true;
    }
  }
}
