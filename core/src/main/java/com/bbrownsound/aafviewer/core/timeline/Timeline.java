package com.bbrownsound.aafviewer.core.timeline;

import com.bbrownsound.aafviewer.core.AafObject;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * A mob laid out in time. Any mob with tracks can be shown this way, not only sequences.
 *
 * @param tracks markers, the main timecode, picture, sound, and then everything else
 * @param startTimecode the timecode at second zero, or null when the mob has no timecode track
 */
public record Timeline(AafObject mob, List<Track> tracks, Timecode startTimecode) {

  /** Lays out a mob. */
  public static Timeline of(AafObject mob, MobIndex mobs) {
    List<Track> tracks = new ArrayList<>();
    for (AafObject slot : mob.children("Slots")) {
      tracks.add(track(slot, mobs));
    }
    Timecode start =
        tracks.stream()
            .filter(t -> t.kind() == Track.Kind.TIMECODE)
            .map(t -> SourceChain.timecodeAt(mob, t.slot(), t.origin()))
            .filter(t -> t != null)
            .findFirst()
            .orElse(null);
    return new Timeline(mob, inViewingOrder(tracks), start);
  }

  /** The time of the first edit unit of any track. It is below zero when a track has an origin. */
  public double startSeconds() {
    return tracks.stream().mapToDouble(t -> t.seconds(0)).min().orElse(0);
  }

  /**
   * The time at which the last clip or other content ends. Timecode tracks do not count, because
   * Pro Tools makes them 24 hours long.
   */
  public double endSeconds() {
    double content = end(tracks.stream().filter(t -> t.kind() != Track.Kind.TIMECODE));
    return content > 0 ? content : end(tracks.stream());
  }

  private static double end(Stream<Track> tracks) {
    return tracks.mapToDouble(Track::endSeconds).max().orElse(0);
  }

  private static Track track(AafObject slot, MobIndex mobs) {
    EditRate rate = EditRate.of(slot);
    AafObject segment = Values.firstChild(slot, "Segment");
    Track.Kind kind = kind(slot, segment);
    List<Block> blocks =
        segment == null ? List.of() : new BlockBuilder(mobs, rate).lane("", segment, 0).blocks();
    long origin = Values.integer(slot, "Origin").orElse(0);
    return new Track(slot, name(slot, kind), kind, rate, origin, new Lane("", blocks));
  }

  private static Track.Kind kind(AafObject slot, AafObject segment) {
    if (slot.isA("EventMobSlot")) {
      return Track.Kind.MARKER;
    }
    String data =
        Optional.ofNullable(segment)
            .flatMap(s -> Values.definitionName(s, "DataDefinition"))
            .orElse("");
    if (data.contains("Timecode")) {
      return Track.Kind.TIMECODE;
    }
    if (data.contains("Picture")) {
      return Track.Kind.PICTURE;
    }
    return data.contains("Sound") ? Track.Kind.SOUND : Track.Kind.OTHER;
  }

  private static String name(AafObject slot, Track.Kind kind) {
    Optional<String> given = slot.text("SlotName").filter(n -> !n.isBlank());
    if (given.isPresent()) {
      return given.get();
    }
    var number = Values.integer(slot, "PhysicalTrackNumber");
    String suffix = number.isPresent() ? Long.toString(number.getAsLong()) : "";
    return switch (kind) {
      case MARKER -> "Markers";
      case TIMECODE -> "TC" + suffix;
      case PICTURE -> "V" + suffix;
      case SOUND -> "A" + suffix;
      case OTHER -> "Track " + Values.integer(slot, "SlotID").orElse(0);
    };
  }

  private static List<Track> inViewingOrder(List<Track> tracks) {
    // The sort keeps tracks of one kind in this order. Pictures are stacked with the first track at
    // the bottom, so those go in backwards.
    List<Track> ordered =
        new ArrayList<>(tracks.stream().filter(t -> t.kind() == Track.Kind.PICTURE).toList());
    Collections.reverse(ordered);
    tracks.stream().filter(t -> t.kind() != Track.Kind.PICTURE).forEach(ordered::add);
    ordered.sort(Comparator.comparing(Track::kind));
    // Avid adds timecode tracks for film and other rates. One is enough above the picture.
    List<Track> timecodes =
        ordered.stream().filter(t -> t.kind() == Track.Kind.TIMECODE).skip(1).toList();
    ordered.removeAll(timecodes);
    ordered.addAll(timecodes);
    return List.copyOf(ordered);
  }
}
