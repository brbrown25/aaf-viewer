package com.bbrownsound.aafviewer.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/** Compares this reader with the AAF SDK, object by object and property by property. */
class InfoDumperComparisonTest {

  /** InfoDumper stops with an error part way through the last object of these. */
  private static final Set<String> CUT_SHORT = Set.of("testExtEnum", "testIndirect");

  static List<Path> samples() {
    // Files that someone adds only for local use have no output to compare with.
    return Samples.healthy().stream().filter(p -> InfoDumperText.isAvailable(nameOf(p))).toList();
  }

  private static String nameOf(Path sample) {
    return sample.toFile().getName().replace(".aaf", "");
  }

  @ParameterizedTest
  @MethodSource("samples")
  void readsTheSameObjectsAsTheSdk(Path sample) throws IOException {
    String name = nameOf(sample);
    List<String> expected = InfoDumperText.expected(name);
    assertFalse(expected.isEmpty(), "InfoDumper printed no objects");
    try (AafFile file = AafFile.open(sample)) {
      List<String> actual = InfoDumperText.actual(file);
      List<String> missing = new ArrayList<>(expected);
      actual.forEach(missing::remove);
      List<String> extra = new ArrayList<>(actual);
      expected.forEach(extra::remove);
      if (CUT_SHORT.contains(name)) {
        assertEquals(1, missing.size());
        assertEquals(1, extra.size());
        return;
      }
      assertEquals(
          String.join("\n", missing.stream().limit(5).toList()),
          String.join("\n", extra.stream().limit(5).toList()),
          () -> "%d of %d objects differ".formatted(missing.size(), expected.size()));
    }
  }
}
