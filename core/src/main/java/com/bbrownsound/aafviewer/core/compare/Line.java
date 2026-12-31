package com.bbrownsound.aafviewer.core.compare;

import com.bbrownsound.aafviewer.core.timeline.Block;
import com.bbrownsound.aafviewer.core.timeline.Lane;
import com.bbrownsound.aafviewer.core.timeline.MobIndex;
import com.bbrownsound.aafviewer.core.timeline.Origin;
import com.bbrownsound.aafviewer.core.timeline.Timeline;
import com.bbrownsound.aafviewer.core.timeline.Track;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The shots of a track, or of one layer of it, in time order.
 *
 * @param key the same in both versions when the track has the same kind, name and layer
 */
record Line(Track.Kind kind, String key, List<Shot> shots) {

  /** Takes a timeline apart. Clips inside effects count as clips of the track. */
  static List<Line> of(Timeline timeline, MobIndex mobs) {
    List<Line> lines = new ArrayList<>();
    Map<String, Integer> seen = new HashMap<>();
    for (Track track : timeline.tracks()) {
      if (track.kind() == Track.Kind.TIMECODE || track.kind() == Track.Kind.MARKER) {
        continue;
      }
      // Avid names tracks alike, so the second A1 is compared with the second A1.
      int number = seen.merge(track.kind() + track.name(), 1, Integer::sum);
      Map<String, List<Shot>> layers = new LinkedHashMap<>();
      layers.put("", new ArrayList<>());
      new Reader(track, mobs, layers)
          .read(track.lane(), List.of(), "", Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY);
      layers.forEach((layer, shots) -> {
        shots.sort(Comparator.comparingDouble(Shot::start));
        lines.add(
            new Line(track.kind(), track.kind() + track.name() + "#" + number + layer, shots));
      });
    }
    return lines;
  }

  private record Reader(Track track, MobIndex mobs, Map<String, List<Shot>> layers) {

    void read(Lane lane, List<Block> parents, String layer, double from, double to) {
      for (Block block : lane.blocks()) {
        double start = Math.max(from, track.seconds(block.visibleStart()));
        double end = Math.min(to, track.seconds(block.visibleEnd()));
        if (end <= start) {
          continue;
        }
        switch (block.kind()) {
          case CLIP, TRANSITION ->
              layers
                  .computeIfAbsent(layer, l -> new ArrayList<>())
                  .add(shot(block, parents, layer, start, end));
          case LAYERS -> {
            // The last lane is the bottom layer, which is what a track without layers has.
            List<Lane> lanes = block.lanes();
            for (int i = 0; i < lanes.size(); i++) {
              int number = lanes.size() - i;
              String name = number == 1 ? layer : layer + ", layer " + number;
              read(lanes.get(i), with(parents, block), name, start, end);
            }
          }
          case EFFECT, CHOICE, OTHER -> {
            // Versions of the same thing count once, and so does what an effect was rendered to.
            boolean one = block.kind() == Block.Kind.CHOICE;
            List<Lane> lanes = block.lanes();
            for (Lane inner : one ? lanes.stream().limit(1).toList() : lanes) {
              if (lanes.size() == 1 || !inner.name().equals("Rendered result")) {
                read(inner, with(parents, block), layer, start, end);
              }
            }
          }
          default -> {
            // Gaps and markers are not compared.
          }
        }
      }
    }

    private static List<Block> with(List<Block> parents, Block block) {
      List<Block> all = new ArrayList<>(parents);
      all.add(block);
      return List.copyOf(all);
    }

    private Shot shot(Block block, List<Block> parents, String layer, double start, double end) {
      boolean transition = block.kind() == Block.Kind.TRANSITION;
      Origin origin =
          transition ? null : Origin.of(block.object(), track.editRate(), mobs).orElse(null);
      boolean named = origin == null || mobs.sourceOf(block.object()).isPresent();
      return new Shot(
          block,
          parents,
          track.name() + layer,
          transition,
          named && !block.label().equals("(no name)") ? block.label() : "",
          origin == null ? "" : origin.source(),
          start,
          end,
          origin == null ? 0 : origin.seconds() + start - track.seconds(block.start()),
          track.editRate().seconds(1));
    }
  }
}
