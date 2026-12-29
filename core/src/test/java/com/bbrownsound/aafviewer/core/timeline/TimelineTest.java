package com.bbrownsound.aafviewer.core.timeline;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bbrownsound.aafviewer.core.AafFile;
import com.bbrownsound.aafviewer.core.AafObject;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class TimelineTest {

  private static final Path ROOT = Path.of(System.getProperty("aaf.samples"));
  private static final Path MULTITRACK = ROOT.resolve("opentimelineio/multitrack.aaf");

  static List<Path> samples() throws IOException {
    try (Stream<Path> files = Files.walk(ROOT)) {
      return files
          .filter(p -> p.toString().endsWith(".aaf") && !p.endsWith("Incomplete.aaf"))
          .sorted()
          .toList();
    }
  }

  @Test
  void laysOutARealProject() throws IOException {
    try (AafFile file = AafFile.open(MULTITRACK)) {
      Timeline timeline = main(file);
      assertEquals("OTIO TEST - multitrack.Exported.01", MobInfo.name(timeline.mob()));
      assertEquals("01:00:00:00", timeline.startTimecode().toString());
      assertEquals(3282 / 24.0, timeline.endSeconds(), 1e-9);
      // Avid adds many timecode tracks. Only the first is above the picture.
      assertEquals(
          List.of(
              Track.Kind.MARKER,
              Track.Kind.TIMECODE,
              Track.Kind.PICTURE,
              Track.Kind.SOUND,
              Track.Kind.OTHER,
              Track.Kind.TIMECODE),
          kinds(timeline));

      Block layers = track(timeline, "Circles").lane().blocks().getFirst();
      assertEquals(Block.Kind.LAYERS, layers.kind());
      assertEquals(
          List.of("Layer 3", "Layer 2", "Layer 1"),
          layers.lanes().stream().map(Lane::name).toList());
      // Whatever a layer holds, it fills the whole sequence.
      layers.lanes().forEach(lane -> assertEquals(3282, lane.end(), lane::name));
    }
  }

  /** The kinds of the tracks in order, with repeats left out. */
  private static List<Track.Kind> kinds(Timeline timeline) {
    List<Track.Kind> kinds = new ArrayList<>();
    for (Track track : timeline.tracks()) {
      if (kinds.isEmpty() || kinds.getLast() != track.kind()) {
        kinds.add(track.kind());
      }
    }
    return kinds;
  }

  @Test
  void followsAClipToItsFile() throws IOException {
    try (AafFile file = AafFile.open(MULTITRACK)) {
      Block layers = track(main(file), "Circles").lane().blocks().getFirst();
      Block clip =
          layers.lanes().getLast().blocks().stream()
              .filter(b -> b.kind() == Block.Kind.CLIP)
              .findFirst()
              .orElseThrow();
      assertEquals("tech.fux (loop)-HD.mp4", clip.label());
      assertEquals(
          List.of("Master clip", "Media file", "Imported from"),
          clip.lanes().stream().map(Lane::name).toList());
    }
  }

  @Test
  void findsTheTimecodeOfATape() throws IOException {
    try (AafFile file = AafFile.open(ROOT.resolve("aaf-sdk/generated/CutsOnly.aaf"))) {
      Block clip = main(file).tracks().getFirst().lane().blocks().getFirst();
      Lane tape = clip.lanes().getLast();
      assertEquals("Tape", tape.name());
      assertEquals("01:00:00:00", tape.blocks().getFirst().detail());
    }
  }

  @Test
  void aTransitionOverlapsTheClipsItJoins() throws IOException {
    try (AafFile file = AafFile.open(ROOT.resolve("aaf-sdk/generated/axExample.aaf"))) {
      List<Block> blocks = track(main(file), "Audio Timeline").lane().blocks();
      Block before = blocks.get(0);
      Block transition = blocks.get(1);
      Block after = blocks.get(2);
      assertEquals(Block.Kind.TRANSITION, transition.kind());
      assertEquals(before.start() + before.length(), transition.start() + transition.length());
      assertEquals(transition.start(), after.start());
      // The cut point is at the start of the transition, so that is where one clip gives way.
      assertEquals(transition.start(), before.visibleEnd());
      assertEquals(transition.start(), after.visibleStart());
    }
  }

  @ParameterizedTest
  @MethodSource("samples")
  void sequencesAreAsLongAsTheySay(Path sample) throws IOException {
    try (AafFile file = AafFile.open(sample)) {
      MobIndex mobs = new MobIndex(file);
      for (AafObject mob : mobs.mobs()) {
        for (Track track : Timeline.of(mob, mobs).tracks()) {
          AafObject segment = Values.firstChild(track.slot(), "Segment");
          long stated = segment == null ? 0 : Values.length(segment);
          if (track.kind() != Track.Kind.MARKER && stated > 0) {
            assertEquals(stated, track.lane().end(), () -> mob + " " + track.name());
          }
          track.lane().blocks().forEach(TimelineTest::checkInside);
        }
      }
    }
  }

  /** Opens every block, to be sure that none goes on for ever or lies outside its parent. */
  private static void checkInside(Block block) {
    assertTrue(block.visibleStart() >= block.start(), block::toString);
    assertTrue(block.visibleEnd() <= block.start() + block.length(), block::toString);
    for (Lane lane : block.lanes()) {
      for (Block inner : lane.blocks()) {
        assertTrue(inner.start() >= block.start(), inner::toString);
        checkInside(inner);
      }
    }
  }

  private static Timeline main(AafFile file) {
    MobIndex mobs = new MobIndex(file);
    return Timeline.of(mobs.main().orElseThrow(), mobs);
  }

  private static Track track(Timeline timeline, String name) {
    return timeline.tracks().stream().filter(t -> t.name().equals(name)).findFirst().orElseThrow();
  }
}
