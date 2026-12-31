package com.bbrownsound.aafviewer.core.report;

import com.bbrownsound.aafviewer.core.AafObject;
import com.bbrownsound.aafviewer.core.timeline.Block;
import com.bbrownsound.aafviewer.core.timeline.Clock;
import com.bbrownsound.aafviewer.core.timeline.Lane;
import com.bbrownsound.aafviewer.core.timeline.MobIndex;
import com.bbrownsound.aafviewer.core.timeline.MobInfo;
import com.bbrownsound.aafviewer.core.timeline.Timecode;
import com.bbrownsound.aafviewer.core.timeline.Timeline;
import com.bbrownsound.aafviewer.core.timeline.Track;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Lists the clips, sources and markers of a timeline, with the times that the timeline shows. */
public final class TimelineLists {

  private static final String MISSING = "Not in this file";

  /**
   * A block and where it is.
   *
   * @param inside the effects and layers around it, or empty when it is directly on the track
   */
  private record Entry(Track track, Block block, String inside) {}

  private final MobIndex mobs;
  private final Clock clock;
  private final List<Entry> clips = new ArrayList<>();
  private final List<Entry> markers = new ArrayList<>();

  public TimelineLists(Timeline timeline, MobIndex mobs) {
    this.mobs = mobs;
    clock = new Clock(timeline);
    timeline.tracks().forEach(t -> collect(t, t.lane(), ""));
    markers.sort(Comparator.comparingDouble(e -> e.track().seconds(e.block().start())));
  }

  private void collect(Track track, Lane lane, String inside) {
    for (Block block : lane.blocks()) {
      switch (block.kind()) {
        case CLIP -> clips.add(new Entry(track, block, inside));
        case MARKER -> markers.add(new Entry(track, block, inside));
        default -> {
          for (Lane inner : block.lanes()) {
            collect(track, inner, path(inside, block.label(), inner.name()));
          }
        }
      }
    }
  }

  private static String path(String outer, String block, String lane) {
    String here = lane.isEmpty() ? block : block + ", " + lane;
    return outer.isEmpty() ? here : outer + " > " + here;
  }

  /** Every clip, also those inside effects and layers. */
  public ListTable clips() {
    List<List<String>> rows = new ArrayList<>();
    for (Entry entry : clips) {
      Block block = entry.block();
      double from = entry.track().seconds(block.start());
      double to = entry.track().seconds(block.start() + block.length());
      List<MobIndex.Source> sources = sources(entry);
      rows.add(
          List.of(
              entry.track().name(),
              block.label(),
              clock.at(from),
              clock.at(to),
              clock.between(from, to),
              sources.isEmpty() ? missingId(block) : MobInfo.name(sources.getLast().mob()),
              timecode(sources),
              entry.inside()));
    }
    return new ListTable(
        "Clips",
        List.of("Track", "Name", "Start", "End", "Length", "Source", "Source timecode", "Inside"),
        rows);
  }

  private List<MobIndex.Source> sources(Entry entry) {
    return mobs.sourcesOf(entry.block().object(), entry.track().editRate());
  }

  /** The timecode nearest to the original recording, which is what finds the material again. */
  private static String timecode(List<MobIndex.Source> sources) {
    return sources.reversed().stream()
        .map(MobIndex.Source::timecode)
        .filter(t -> t != null)
        .findFirst()
        .map(Timecode::toString)
        .orElse("");
  }

  /** The identifier of a source that is not in the file, or empty when there is no source. */
  private static String missingId(Block clip) {
    return clip.object().value("SourceID").map(Object::toString).filter(i -> !isZero(i)).orElse("");
  }

  private static boolean isZero(String id) {
    return id.chars().filter(Character::isLetterOrDigit).allMatch(c -> c == '0');
  }

  /** Every file and tape that the clips come from, and how many clips use it. */
  public ListTable sources() {
    Map<Object, List<String>> descriptions = new LinkedHashMap<>();
    Map<Object, Integer> uses = new LinkedHashMap<>();
    for (Entry entry : clips) {
      List<MobIndex.Source> sources = sources(entry);
      for (AafObject mob : physical(sources)) {
        descriptions.putIfAbsent(
            mob, List.of(MobInfo.role(mob), MobInfo.name(mob), MobInfo.fileName(mob).orElse("")));
        uses.merge(mob, 1, Integer::sum);
      }
      String missing = sources.isEmpty() ? missingId(entry.block()) : "";
      if (!missing.isEmpty()) {
        descriptions.putIfAbsent(missing, List.of(MISSING, missing, ""));
        uses.merge(missing, 1, Integer::sum);
      }
    }
    List<List<String>> rows = new ArrayList<>();
    descriptions.forEach((key, texts) -> {
      List<String> row = new ArrayList<>(texts);
      row.add(Integer.toString(uses.get(key)));
      rows.add(row);
    });
    return new ListTable("Sources", List.of("Kind", "Name", "File", "Clips"), rows);
  }

  /** The files and tapes among the steps or, when the file has none of those, the last step. */
  private static List<AafObject> physical(List<MobIndex.Source> sources) {
    List<AafObject> found =
        sources.stream().map(MobIndex.Source::mob).filter(m -> m.isA("SourceMob")).toList();
    return found.isEmpty() && !sources.isEmpty() ? List.of(sources.getLast().mob()) : found;
  }

  /** Every marker in order of time. The name is that of whoever made it, if the file says so. */
  public ListTable markers() {
    List<List<String>> rows = new ArrayList<>();
    for (Entry entry : markers) {
      AafObject marker = entry.block().object();
      rows.add(
          List.of(
              clock.at(entry.track().seconds(entry.block().start())),
              // Avid's own spelling comes first.
              marker
                  .text("CommentMarkerUSer")
                  .or(() -> marker.text("CommentMarkerUser"))
                  .orElse(""),
              marker.text("Comment").orElse("")));
    }
    return new ListTable("Markers", List.of("Timecode", "Name", "Comment"), rows);
  }
}
