package com.bbrownsound.aafviewer.core.compare;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bbrownsound.aafviewer.core.AafFile;
import com.bbrownsound.aafviewer.core.AafObject;
import com.bbrownsound.aafviewer.core.compare.Change.Kind;
import com.bbrownsound.aafviewer.core.timeline.MobIndex;
import com.bbrownsound.aafviewer.core.timeline.Timeline;
import com.bbrownsound.aafviewer.core.timeline.Track;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class ComparisonTest {

  private static final Path ROOT = Path.of(System.getProperty("aaf.samples"));

  static List<Path> samples() throws IOException {
    try (Stream<Path> files = Files.walk(ROOT)) {
      return files
          .filter(p -> p.toString().endsWith(".aaf") && !p.endsWith("Incomplete.aaf"))
          .sorted()
          .toList();
    }
  }

  // Crafted lines. Times are in seconds, and 25 units make a second.

  private static Shot clip(String name, double start, double end, double in) {
    return new Shot(null, List.of(), "V1", false, name, "id-" + name, start, end, in, 0.04);
  }

  private static Shot transition(String name, double start, double end) {
    return new Shot(null, List.of(), "V1", true, name, "", start, end, 0, 0.04);
  }

  private static Shot at(Shot s, double shift) {
    return with(s, s.source(), s.start() + shift, s.end() + shift, s.sourceStart());
  }

  private static Shot with(Shot s, String source, double start, double end, double in) {
    return new Shot(
        s.block(),
        s.parents(),
        s.track(),
        s.transition(),
        s.name(),
        source,
        start,
        end,
        in,
        s.unit());
  }

  private static Line line(String key, List<Shot> shots) {
    return new Line(Track.Kind.PICTURE, key, shots);
  }

  private static List<Change> compare(List<Shot> before, List<Shot> after) {
    return Comparison.of(List.of(line("V1", before)), List.of(line("V1", after)));
  }

  /** Clips of 10 seconds, one after the other. */
  private static List<Shot> cut(String names) {
    List<Shot> shots = new ArrayList<>();
    for (int i = 0; i < names.length(); i++) {
      shots.add(clip(names.substring(i, i + 1), i * 10, i * 10 + 10, 100));
    }
    return shots;
  }

  private static List<Shot> each(List<Shot> shots, UnaryOperator<Shot> change) {
    return new ArrayList<>(shots.stream().map(change).toList());
  }

  /** The changes in short: the kind, the clip, and the shift of what follows. */
  private static List<String> texts(List<Change> changes) {
    return changes.stream()
        .map(c ->
            c.kind()
                + " "
                + String.join(
                    "",
                    c.after().isEmpty()
                        ? c.before().stream().map(Shot::name).toList()
                        : c.after().stream().map(Shot::name).toList())
                + (Math.abs(c.shift()) < 1e-6 ? "" : " %+.0f".formatted(c.shift())))
        .toList();
  }

  @Test
  void anInsertionIsOneChange() {
    assertEquals(List.of("ADDED x +10"), texts(compare(cut("abcdef"), cut("abxcdef"))));
  }

  @Test
  void aRemovalIsOneChange() {
    assertEquals(List.of("REMOVED c -10"), texts(compare(cut("abcdef"), cut("abdef"))));
  }

  @Test
  void addingAtTheEndMovesNothing() {
    assertEquals(List.of("ADDED x"), texts(compare(cut("abc"), cut("abcx"))));
  }

  @Test
  void aClipInTheSamePlaceIsAReplacement() {
    List<Change> changes = compare(cut("abcd"), cut("abxd"));
    assertEquals(List.of("REPLACED x"), texts(changes));
    assertEquals("c", changes.getFirst().before().getFirst().name());
  }

  @Test
  void aTrimThatClosesTheGapIsOneChange() {
    List<Shot> after = cut("abcd");
    after.set(1, clip("b", 10, 16, 100));
    after.set(2, at(after.get(2), -4));
    after.set(3, at(after.get(3), -4));
    assertEquals(List.of("TRIMMED b -4"), texts(compare(cut("abcd"), after)));
  }

  @Test
  void aTrimThatLeavesAGapMovesNothing() {
    List<Shot> after = cut("abcd");
    after.set(1, clip("b", 13, 20, 103));
    assertEquals(List.of("TRIMMED b"), texts(compare(cut("abcd"), after)));
  }

  @Test
  void anotherPartOfTheSameMaterialIsATrim() {
    List<Shot> after = cut("abc");
    after.set(1, clip("b", 10, 20, 102));
    assertEquals(List.of("TRIMMED b"), texts(compare(cut("abc"), after)));
  }

  @Test
  void clipsThatSlideTogetherAreOneMove() {
    List<Shot> before = cut("abcdef");
    before.remove(1);
    before.remove(3);
    List<Shot> after = new ArrayList<>(before);
    after.set(1, at(after.get(1), -3));
    after.set(2, at(after.get(2), -3));
    assertEquals(List.of("MOVED cd"), texts(compare(before, after)));
  }

  @Test
  void aNewGapMovesEverythingAfterIt() {
    List<Shot> after = each(cut("abcd"), s -> s.start() < 20 ? s : at(s, 5));
    assertEquals(List.of("MOVED c +5"), texts(compare(cut("abcd"), after)));
  }

  @Test
  void aGapOnTheOtherTracksIsPartOfTheInsertion() {
    List<Shot> sound = cut("pqrs");
    List<Shot> later = each(sound, s -> s.start() < 20 ? s : at(s, 10));
    List<Change> changes =
        Comparison.of(
            List.of(line("V1", cut("abcd")), line("A1", sound), line("A2", sound)),
            List.of(line("V1", cut("abxcd")), line("A1", later), line("A2", later)));
    assertEquals(List.of("ADDED x +10"), texts(changes));
  }

  @Test
  void aClipThatChangesPlacesIsAMove() {
    List<Change> changes = compare(cut("abcde"), cut("acdbe"));
    assertEquals(List.of("MOVED b"), texts(changes));
    assertEquals(10, changes.getFirst().before().getFirst().start());
    assertEquals(30, changes.getFirst().after().getFirst().start());
  }

  @Test
  void aClipOnAnotherTrackIsAMove() {
    List<Shot> without = cut("abc");
    Shot moved = without.remove(1);
    List<Change> changes =
        Comparison.of(
            List.of(line("V1", cut("abc")), line("V2", List.of())),
            List.of(line("V1", without), line("V2", List.of(moved))));
    assertEquals(List.of("MOVED b"), texts(changes));
  }

  @Test
  void aTransitionIsAddedWithoutTrimmingTheClips() {
    List<Shot> after = cut("ab");
    after.add(1, transition("Dissolve", 9.5, 10.5));
    assertEquals(List.of("ADDED Dissolve"), texts(compare(cut("ab"), after)));
    List<Shot> longer = cut("ab");
    longer.add(1, transition("Dissolve", 9, 11));
    assertEquals(List.of("TRIMMED Dissolve"), texts(compare(after, longer)));
  }

  @Test
  void theChangeThatMovedTheRestIsTheOneToSaySo() {
    List<Shot> after = cut("abc");
    after.set(0, clip("a", 0, 6, 100));
    after.set(1, at(after.get(1), -4));
    after.set(2, at(after.get(2), -4));
    after.add(1, transition("Dissolve", 5.5, 6.5));
    assertEquals(List.of("TRIMMED a -4", "ADDED Dissolve"), texts(compare(cut("abc"), after)));
  }

  @Test
  void newIdentifiersAreNotAChange() {
    UnaryOperator<Shot> renamed =
        s -> with(s, "new " + s.source(), s.start(), s.end(), s.sourceStart());
    assertEquals(List.of(), compare(cut("abcabc"), each(cut("abcabc"), renamed)));
    assertEquals(
        List.of("ADDED x +10"), texts(compare(cut("abcabc"), each(cut("abxcabc"), renamed))));
  }

  @Test
  void renamedTracksArePairedByWhatTheyHold() {
    assertEquals(
        List.of(),
        Comparison.of(
            List.of(line("V1", cut("abc")), line("V2", cut("def"))),
            List.of(line("Titles", cut("def")), line("Main", cut("abc")))));
  }

  @Test
  void aNewTrackAddsItsClips() {
    assertEquals(
        List.of("ADDED x", "ADDED y"),
        texts(
            Comparison.of(
                List.of(line("V1", cut("ab"))),
                List.of(line("V1", cut("ab")), line("V2", cut("xy"))))));
  }

  @Test
  void aLongSequenceIsQuick() {
    Random random = new Random(1);
    List<Shot> before = new ArrayList<>();
    for (int i = 0; i < 8000; i++) {
      // Few sources with much in common, which is the hardest case.
      before.add(clip("s" + random.nextInt(5), i * 2, i * 2 + 2, random.nextInt(3000) / 25.0));
    }
    List<Shot> after = new ArrayList<>();
    double shift = 0;
    for (int i = 0; i < before.size(); i++) {
      if (i % 100 == 50) {
        after.add(clip("new" + i, i * 2 + shift, i * 2 + shift + 3, 0));
        shift += 3;
      }
      after.add(at(before.get(i), shift));
    }
    long start = System.nanoTime();
    List<Change> changes = compare(before, after);
    assertEquals(80, changes.size());
    assertTrue(changes.stream().allMatch(c -> c.kind() == Kind.ADDED));
    assertTrue(System.nanoTime() - start < 10_000_000_000L);
  }

  @ParameterizedTest
  @MethodSource("samples")
  void aFileIsTheSameAsItself(Path sample) throws IOException {
    try (AafFile one = AafFile.open(sample);
        AafFile two = AafFile.open(sample)) {
      MobIndex before = new MobIndex(one);
      MobIndex after = new MobIndex(two);
      for (int i = 0; i < before.mobs().size(); i++) {
        AafObject mob = before.mobs().get(i);
        List<Change> changes =
            Comparison.of(
                Timeline.of(mob, before), before, Timeline.of(after.mobs().get(i), after), after);
        assertEquals(List.of(), changes, mob::toString);
      }
    }
  }

  @Test
  void findsTheClipsInsideEffectsAndLayers() throws IOException {
    try (AafFile file = AafFile.open(ROOT.resolve("opentimelineio/multitrack.aaf"))) {
      MobIndex mobs = new MobIndex(file);
      List<Line> lines = Line.of(Timeline.of(mobs.main().orElseThrow(), mobs), mobs);
      List<Shot> layers =
          lines.stream()
              .filter(l -> l.kind() == Track.Kind.PICTURE)
              .flatMap(l -> l.shots().stream())
              .toList();
      assertEquals(
          List.of("Circles", "Circles", "Circles", "Circles, layer 2", "Circles, layer 3"),
          layers.stream().map(Shot::track).sorted().toList());
      assertTrue(layers.stream().noneMatch(s -> s.source().isEmpty()));
      List<Shot> sound =
          lines.stream()
              .filter(l -> l.kind() == Track.Kind.SOUND)
              .flatMap(l -> l.shots().stream())
              .toList();
      assertTrue(sound.stream().allMatch(s -> !s.parents().isEmpty()));

      // The same edit again, as another version of the file would have it.
      List<Line> changed =
          lines.stream()
              .map(l ->
                  new Line(
                      l.kind(),
                      l.key(),
                      l.shots().stream().filter(s -> !s.name().startsWith("KOLL")).toList()))
              .toList();
      long removed =
          lines.stream()
              .flatMap(l -> l.shots().stream())
              .filter(s -> s.name().startsWith("KOLL"))
              .count();
      List<Change> changes = Comparison.of(lines, changed);
      assertEquals(removed, changes.stream().filter(c -> c.kind() == Kind.REMOVED).count());
      assertEquals(removed, changes.size());
    }
  }

  @Test
  void differentSequencesDiffer() throws IOException {
    try (AafFile one = AafFile.open(ROOT.resolve("opentimelineio/multitrack.aaf"));
        AafFile two = AafFile.open(ROOT.resolve("opentimelineio/transitions.aaf"))) {
      MobIndex before = new MobIndex(one);
      MobIndex after = new MobIndex(two);
      Timeline first = Timeline.of(before.main().orElseThrow(), before);
      Timeline second = Timeline.of(after.main().orElseThrow(), after);
      List<Change> there = Comparison.of(first, before, second, after);
      List<Change> back = Comparison.of(second, after, first, before);
      assertTrue(there.stream().anyMatch(c -> c.kind() == Kind.ADDED));
      assertTrue(back.stream().anyMatch(c -> c.kind() == Kind.REMOVED));
    }
  }
}
