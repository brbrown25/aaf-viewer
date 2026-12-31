package com.bbrownsound.aafviewer.core;

import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/** Finds the sample files that the repository keeps in {@code samples}. */
public final class Samples {

  static final Path ROOT = Path.of(System.getProperty("aaf.samples"));

  /** The one sample that is broken on purpose: the program writing it stopped half way. */
  static final Path INCOMPLETE = ROOT.resolve("aaf-sdk/generated/Incomplete.aaf");

  /** A sequence with layers, markers and sound, exported from Media Composer. */
  public static final Path MULTITRACK = ROOT.resolve("opentimelineio/multitrack.aaf");

  /** A sequence with many effects between its clips, exported from Media Composer. */
  public static final Path TRANSITIONS = ROOT.resolve("opentimelineio/transitions.aaf");

  /** Included sound without a header of its own. */
  public static final Path PCM = ROOT.resolve("aaf-sdk/original/ExportPCM_NoCodecDef.aaf");

  private Samples() {}

  /** Every sample that should open without a problem. */
  public static List<Path> healthy() {
    try (Stream<Path> files = Files.walk(ROOT)) {
      return files
          .filter(p -> p.toString().endsWith(".aaf") && !p.equals(INCOMPLETE))
          .sorted()
          .toList();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  /** A sample that is not published, so the test that asks for it is skipped without it. */
  static Path converted(String name) {
    Path sample = ROOT.resolve("aaf-sdk/converted/" + name + ".aaf");
    assumeTrue(Files.exists(sample), () -> sample + " is not here");
    return sample;
  }

  public static Path generated(String name) {
    return ROOT.resolve("aaf-sdk/generated/" + name + ".aaf");
  }

  /** The object and everything below it, parents first. */
  static List<AafObject> tree(AafObject top) {
    List<AafObject> all = new ArrayList<>();
    all.add(top);
    for (AafProperty property : top.properties()) {
      property.children().forEach(child -> all.addAll(tree(child)));
    }
    return all;
  }
}
