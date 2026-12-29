package com.bbrownsound.aafviewer.app;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

/** Finds the sample files that the repository keeps in {@code samples}. */
final class Samples {

  private static final Path ROOT = Path.of(System.getProperty("aaf.samples"));

  static final Path MULTITRACK = ROOT.resolve("opentimelineio/multitrack.aaf");

  private Samples() {}

  /** Every sample except the one that is broken on purpose. */
  static List<Path> healthy() throws IOException {
    try (Stream<Path> files = Files.walk(ROOT)) {
      return files
          .filter(p -> p.toString().endsWith(".aaf") && !p.endsWith("Incomplete.aaf"))
          .sorted()
          .toList();
    }
  }
}
