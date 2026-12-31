package com.bbrownsound.aafviewer.app;

import com.bbrownsound.aafviewer.core.timeline.Timeline;
import com.bbrownsound.aafviewer.core.timeline.Track;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

/** Which tracks of a timeline, and which groups of tracks, are folded into a thin row. */
final class Folds {

  private final Timeline timeline;
  private final Set<Track.Kind> groups = EnumSet.noneOf(Track.Kind.class);
  private final Set<Track> tracks = Collections.newSetFromMap(new IdentityHashMap<>());

  /** Starts with only picture and sound open, or with everything open when there is neither. */
  Folds(Timeline timeline) {
    this.timeline = timeline;
    if (timeline.tracks().stream().anyMatch(t -> isContent(t.kind()))) {
      timeline.tracks().stream().map(Track::kind).filter(k -> !isContent(k)).forEach(groups::add);
    }
  }

  private static boolean isContent(Track.Kind kind) {
    return kind == Track.Kind.PICTURE || kind == Track.Kind.SOUND;
  }

  boolean isFolded(Track.Kind group) {
    return groups.contains(group);
  }

  /** Whether the track itself is folded, whatever its group is. */
  boolean isFolded(Track track) {
    return tracks.contains(track);
  }

  void fold(Track.Kind group, boolean folded) {
    set(groups, group, folded);
  }

  void fold(Track track, boolean folded) {
    set(tracks, track, folded);
  }

  private static <T> void set(Collection<T> all, T item, boolean present) {
    if (present) {
      all.add(item);
    } else {
      all.remove(item);
    }
  }

  /** The tracks that have a row of their own, because their group is open. */
  List<Track> listed() {
    return timeline.tracks().stream().filter(t -> !isFolded(t.kind())).toList();
  }

  boolean allListedFolded() {
    return listed().stream().allMatch(this::isFolded);
  }
}
