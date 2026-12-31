package com.bbrownsound.aafviewer.core.report;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bbrownsound.aafviewer.core.AafFile;
import com.bbrownsound.aafviewer.core.AafObject;
import com.bbrownsound.aafviewer.core.timeline.MobIndex;
import com.bbrownsound.aafviewer.core.timeline.Timeline;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class TimelineListsTest {

  private static final Path ROOT = Path.of(System.getProperty("aaf.samples"));

  static List<Path> samples() throws IOException {
    try (Stream<Path> files = Files.walk(ROOT)) {
      return files
          .filter(p -> p.toString().endsWith(".aaf") && !p.endsWith("Incomplete.aaf"))
          .sorted()
          .toList();
    }
  }

  @Test
  void listsClipsInsideLayersAndEffects() throws IOException {
    try (AafFile file = AafFile.open(ROOT.resolve("opentimelineio/multitrack.aaf"))) {
      List<List<String>> clips = main(file).clips().rows();
      assertEquals(21, clips.size());
      assertEquals(
          List.of(
              "Circles",
              "KOLL-HD.mp4",
              "01:00:49:22",
              "01:01:16:14",
              "00:00:26:16",
              "KOLL-HD.mp4",
              "01:00:00:00",
              "3 layers, Layer 3"),
          clips.getFirst());
      // A later part of a file starts at a later timecode in it.
      List<String> later = clips.get(7);
      assertEquals("Audio Pan, Input", later.get(7));
      assertEquals("01:00:20:02", later.get(6));
    }
  }

  @Test
  void listsMarkersInOrderOfTime() throws IOException {
    try (AafFile file = AafFile.open(ROOT.resolve("opentimelineio/multitrack.aaf"))) {
      assertEquals(
          List.of(
              List.of("01:00:15:15", "joshm", "v1 red tech"),
              List.of("01:00:27:17", "joshm", "v2 green hawk"),
              List.of("01:00:45:20", "joshm", "v3 cyan filler")),
          main(file).markers().rows());
    }
  }

  @Test
  void countsHowOftenASourceIsUsed() throws IOException {
    try (AafFile file = AafFile.open(ROOT.resolve("opentimelineio/multitrack.aaf"))) {
      assertTrue(
          main(file)
              .sources()
              .rows()
              .contains(List.of("Imported from", "KOLL-HD.mp4", "KOLL-HD.mp4", "4")));
    }
  }

  @Test
  void aTapeGivesItsTimecode() throws IOException {
    try (AafFile file = AafFile.open(ROOT.resolve("aaf-sdk/generated/CutsOnly.aaf"))) {
      TimelineLists lists = main(file);
      assertEquals(
          List.of(
              "SLOT1",
              "A Master Mob",
              "0:00:00.00",
              "0:00:01.00",
              "0:00:01.00",
              "A Tape Mob",
              "01:00:00:00",
              ""),
          lists.clips().rows().getFirst());
      assertEquals(List.of("Tape", "A Tape Mob", "", "1"), lists.sources().rows().getLast());
    }
  }

  @ParameterizedTest
  @MethodSource("samples")
  void everyMobGivesFullRows(Path sample) throws IOException {
    try (AafFile file = AafFile.open(sample)) {
      MobIndex mobs = new MobIndex(file);
      for (AafObject mob : mobs.mobs()) {
        TimelineLists lists = new TimelineLists(Timeline.of(mob, mobs), mobs);
        for (ListTable table : List.of(lists.clips(), lists.sources(), lists.markers())) {
          table.rows().forEach(r -> assertEquals(table.columns().size(), r.size()));
        }
      }
    }
  }

  private static TimelineLists main(AafFile file) {
    MobIndex mobs = new MobIndex(file);
    return new TimelineLists(Timeline.of(mobs.main().orElseThrow(), mobs), mobs);
  }
}
