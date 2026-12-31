package com.bbrownsound.aafviewer.core.check;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bbrownsound.aafviewer.core.AafFile;
import com.bbrownsound.aafviewer.core.AafObject;
import com.bbrownsound.aafviewer.core.Edits;
import com.bbrownsound.aafviewer.core.Samples;
import com.bbrownsound.aafviewer.core.check.Finding.Area;
import com.bbrownsound.aafviewer.core.check.Finding.Place;
import com.bbrownsound.aafviewer.core.timeline.MobIndex;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.function.Consumer;
import org.apache.poi.poifs.filesystem.DirectoryNode;
import org.apache.poi.poifs.filesystem.Entry;
import org.apache.poi.poifs.filesystem.POIFSFileSystem;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Each rule gets a file that passes it, and one that has just that thing wrong. */
class CheckTest {

  private static final Path CUTS = Samples.generated("CutsOnly");

  @Test
  void healthyFilesAreValid() throws IOException {
    for (Path sample : List.of(CUTS, Samples.MULTITRACK, Samples.TRANSITIONS)) {
      try (AafFile file = AafFile.open(sample)) {
        assertEquals(List.of(), check(file).findings(Area.FILE), sample::toString);
        assertEquals("Nothing found by these checks", check(file).summary(Area.FILE));
      }
    }
  }

  @Test
  void findsPartsThatCannotBeRead(@TempDir Path folder) throws IOException {
    Path damaged = folder.resolve("damaged.aaf");
    try (InputStream in = Files.newInputStream(CUTS);
        POIFSFileSystem container = new POIFSFileSystem(in);
        var out = Files.newOutputStream(damaged)) {
      assertTrue(emptyFirst(container.getRoot(), "Mobs"));
      container.writeFilesystem(out);
    }
    try (AafFile file = AafFile.open(damaged)) {
      assertFalse(places(file, "Parts of the file could not be read").isEmpty());
    }
  }

  /** Empties the first folder whose name starts with a text, so that its object is damaged. */
  private static boolean emptyFirst(DirectoryNode folder, String name) throws IOException {
    for (Entry entry : folder) {
      if (entry instanceof DirectoryNode child) {
        if (child.getName().startsWith(name)) {
          child.getEntry("properties").delete();
          return true;
        }
        if (emptyFirst(child, name)) {
          return true;
        }
      }
    }
    return false;
  }

  @Test
  void findsUnknownClasses() throws IOException {
    finds(
        "Objects of a kind that the file does not describe",
        CUTS,
        file -> Edits.addUnknownObject(first(file, "CompositionMob"), "Slots"));
  }

  @Test
  void findsMissingProperties() throws IOException {
    List<Place> places =
        finds(
            "Required information is missing",
            CUTS,
            file -> Edits.remove(first(file, "CompositionMob"), "MobID"));
    assertEquals("CompositionMob \"A Composition Mob\" has no MobID", places.getFirst().text());
  }

  @Test
  void findsValuesOfTheWrongType() throws IOException {
    finds(
        "Values that do not fit their type",
        CUTS,
        file -> Edits.cutShort(first(file, "Filler"), "Length"));
  }

  @Test
  void findsReferencesToTracksThatDoNotExist() throws IOException {
    List<Place> places =
        finds(
            "References that lead nowhere",
            CUTS,
            file -> Edits.set(clip(file), "SourceMobSlotID", 99));
    assertEquals("Track 99 of A Master Mob", places.getFirst().text());
  }

  @Test
  void findsReferencesToDefinitionsThatDoNotExist() throws IOException {
    finds(
        "References that lead nowhere",
        CUTS,
        file -> Edits.breakReference(first(file, "Filler"), "DataDefinition"));
  }

  @Test
  void findsMobsWithTheSameIdentifier() throws IOException {
    finds(
        "Mobs that share an identifier",
        CUTS,
        file -> Edits.copy(first(file, "MasterMob"), first(file, "CompositionMob"), "MobID"));
  }

  @Test
  void findsLengthsThatDoNotAddUp() throws IOException {
    List<Place> places =
        finds(
            "Sequences whose length does not match their parts",
            CUTS,
            file -> Edits.set(clip(file).parent(), "Length", 1041L));
    assertTrue(places.getFirst().text().endsWith("says 1,041, but its parts add up to 40"));
  }

  @Test
  void findsSourcesThatAreNotInTheFile() throws IOException {
    List<Place> places =
        finds(
            "Sources that are not in the file",
            CUTS,
            file -> Edits.setUnknownMob(clip(file), "SourceID"));
    assertEquals("Used in A Composition Mob, track SLOT1", places.getFirst().text());
  }

  @Test
  void tellsIncludedMediaFromLinkedMedia() throws IOException {
    String title = "Media that is not included";
    try (AafFile file = AafFile.open(CUTS)) {
      assertEquals(
          "AnotherFile.aaf, expected at AnotherFile.aaf", places(file, title).getFirst().text());
    }
    Path included = CUTS.resolveSibling("../original/ExportPCM_NoCodecDef.aaf");
    try (AafFile file = AafFile.open(included)) {
      assertEquals(List.of(), places(file, title));
    }
  }

  @Test
  void findsMixedFrameRates() throws IOException {
    String title = "Different frame rates";
    try (AafFile file = AafFile.open(Samples.MULTITRACK)) {
      assertEquals(List.of(), places(file, title));
    }
    try (AafFile file = AafFile.open(Samples.MULTITRACK.resolveSibling("2997fps-DFTC.aaf"))) {
      List<Place> places = places(file, title);
      assertEquals(2, places.size());
      assertTrue(places.getFirst().text().startsWith("29.970 frames a second"));
    }
  }

  @Test
  void findsMixedSampleRates() throws IOException {
    List<Place> places =
        finds(
            "Different sample rates",
            Samples.MULTITRACK,
            file ->
                Edits.setRational(first(file, "PCMDescriptor"), "AudioSamplingRate", 44_100, 1));
    assertTrue(places.stream().anyMatch(p -> p.text().startsWith("44,100 samples a second")));
  }

  @Test
  void findsShortHandles() throws IOException {
    String title = "Clips with handles shorter than 1 second";
    try (AafFile file = AafFile.open(CUTS)) {
      assertEquals(
          "A Master Mob in A Composition Mob, track SLOT1: 0 s before, 59.06 s after",
          places(file, title).getFirst().text());
      // 30 units are just over a second at 29.97.
      Edits.set(clip(file), "StartTime", 30L);
      assertEquals(List.of(), places(file, title));
      Edits.set(clip(file), "StartTime", 29L);
      assertEquals(1, places(file, title).size());
    }
  }

  @Test
  void listsEffectsOnce() throws IOException {
    try (AafFile file = AafFile.open(Samples.MULTITRACK)) {
      List<Place> places = places(file, "Effects are used");
      assertEquals(List.of("Audio Pan (2 times)"), places.stream().map(Place::text).toList());
    }
    try (AafFile file = AafFile.open(CUTS)) {
      assertEquals(List.of(), places(file, "Effects are used"));
    }
  }

  @Test
  void findsClipsWithoutAName() throws IOException {
    finds(
        "Clips or sequences without a name",
        CUTS,
        file -> Edits.remove(first(file, "MasterMob"), "Name"));
  }

  @Test
  void findsAMissingTimecodeTrack() throws IOException {
    String title = "The main sequence has no timecode";
    try (AafFile file = AafFile.open(CUTS)) {
      assertEquals(1, places(file, title).size());
    }
    try (AafFile file = AafFile.open(Samples.MULTITRACK)) {
      assertEquals(List.of(), places(file, title));
    }
  }

  @Test
  void findsClipsWithoutSourceTimecode() throws IOException {
    String title = "Clips without a source timecode";
    try (AafFile file = AafFile.open(Samples.generated("axExample"))) {
      assertEquals("Video Mob A", places(file, title).getFirst().text());
    }
    try (AafFile file = AafFile.open(Samples.MULTITRACK)) {
      assertEquals(List.of(), places(file, title));
    }
  }

  @Test
  void everyFindingLeadsSomewhereAndSaysWhy() throws IOException {
    for (Path sample : Samples.healthy()) {
      try (AafFile file = AafFile.open(sample)) {
        for (Finding finding : check(file).findings()) {
          assertTrue(finding.why().endsWith("."), finding::title);
          finding.places().forEach(p -> assertNotNull(p.object(), p::text));
        }
      }
    }
  }

  @Test
  void theReportHasEveryFinding() throws IOException {
    try (AafFile file = AafFile.open(Samples.MULTITRACK)) {
      Check check = check(file);
      assertEquals("1 warning, 2 notes", check.summary(Area.HANDOVER));
      String page = CheckReport.html(check, file, "a <b> & c.aaf", LocalDate.of(2026, 12, 31));
      assertTrue(page.contains("a &lt;b&gt; &amp; c.aaf"));
      assertTrue(page.contains("31 December 2026"));
      assertTrue(page.contains("Avid Technology, Inc. Avid Media Composer 8.6.3.43955<"));
      long lines =
          check.findings().stream().mapToLong(f -> f.places().size()).sum()
              + Check.checked(Area.FILE).size()
              + Check.checked(Area.HANDOVER).size()
              + Check.notChecked().size();
      // The table at the top has three more cells.
      assertEquals(lines + 3, page.split("<td>", -1).length - 1);
    }
  }

  /** Checks that something is found only after a change, and returns where. */
  private static List<Place> finds(String title, Path sample, Consumer<AafFile> change)
      throws IOException {
    try (AafFile file = AafFile.open(sample)) {
      assertEquals(List.of(), places(file, title));
      change.accept(file);
      List<Place> places = places(file, title);
      assertFalse(places.isEmpty(), title);
      return places;
    }
  }

  private static List<Place> places(AafFile file, String title) {
    return check(file).findings().stream()
        .filter(f -> f.title().equals(title))
        .flatMap(f -> f.places().stream())
        .toList();
  }

  private static Check check(AafFile file) {
    return Check.of(file, new MobIndex(file));
  }

  private static AafObject first(AafFile file, String className) {
    return Edits.all(file, className).getFirst();
  }

  /** The clip on the sequence. */
  private static AafObject clip(AafFile file) {
    return Edits.all(file, "SourceClip").stream()
        .filter(c -> FileRules.owner(c).startsWith("A Composition Mob"))
        .findFirst()
        .orElseThrow();
  }
}
