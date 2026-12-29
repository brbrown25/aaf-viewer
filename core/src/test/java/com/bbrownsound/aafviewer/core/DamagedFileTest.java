package com.bbrownsound.aafviewer.core;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Arrays;
import java.util.Random;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Damaged files open as far as possible, or are refused with a message a person can read. */
class DamagedFileTest {

  private final Path dir;

  DamagedFileTest(@TempDir Path dir) {
    this.dir = dir;
  }

  @Test
  void refusesAFileThatWasNeverFinished() {
    var e = assertThrows(AafFormatException.class, () -> AafFile.open(Samples.INCOMPLETE));
    assertTrue(e.getMessage().contains("Incomplete.aaf has no AAF header"), e.getMessage());
  }

  @Test
  void refusesOtherFormats() throws IOException {
    Path text = Files.writeString(dir.resolve("notes.aaf"), "This is not an AAF file. ".repeat(99));
    var e = assertThrows(AafFormatException.class, () -> AafFile.open(text));
    assertTrue(e.getMessage().contains("notes.aaf is not an AAF file"), e.getMessage());
  }

  @Test
  void refusesAnEmptyFile() throws IOException {
    Path empty = Files.createFile(dir.resolve("empty.aaf"));
    assertThrows(AafFormatException.class, () -> AafFile.open(empty));
  }

  @Test
  void refusesAMissingFile() {
    var e = assertThrows(AafFormatException.class, () -> AafFile.open(dir.resolve("missing.aaf")));
    assertTrue(e.getMessage().contains("does not exist"), e.getMessage());
  }

  @Test
  void reportsWhatItSkipped() throws IOException {
    byte[] bytes = Files.readAllBytes(Samples.generated("CutsOnly"));
    byte[] name = "Mobs-1901 index".getBytes(StandardCharsets.UTF_16LE);
    int at = indexOf(bytes, name);
    bytes[at] = 'X';
    Path damaged = Files.write(dir.resolve("damaged.aaf"), bytes);
    try (AafFile file = AafFile.open(damaged)) {
      assertTrue(file.mobs().isEmpty());
      assertFalse(file.problems().isEmpty());
    }
  }

  @ParameterizedTest
  @ValueSource(ints = {1, 2, 3, 4})
  void survivesRandomDamage(int seed) throws IOException {
    byte[] original = Files.readAllBytes(Samples.generated("CutsOnly"));
    Random random = new Random(seed);
    for (int round = 0; round < 60; round++) {
      byte[] bytes =
          round % 4 == 0
              ? Arrays.copyOf(original, random.nextInt(original.length))
              : original.clone();
      for (int i = 0; i < 1 + random.nextInt(200); i++) {
        if (bytes.length > 8) {
          // The first bytes are left alone, or every file would be refused at once.
          bytes[8 + random.nextInt(bytes.length - 8)] = (byte) random.nextInt();
        }
      }
      Path damaged = Files.write(dir.resolve("damaged.aaf"), bytes);
      assertTimeoutPreemptively(
          Duration.ofSeconds(10),
          () -> openAndReadEverything(damaged),
          "seed %d, round %d".formatted(seed, round));
    }
  }

  private static void openAndReadEverything(Path path) throws IOException {
    try (AafFile file = AafFile.open(path)) {
      for (AafObject object : Samples.tree(file.root())) {
        object.properties().forEach(AafProperty::toString);
      }
    } catch (AafFormatException e) {
      assertFalse(e.getMessage().isBlank());
    }
  }

  private static int indexOf(byte[] bytes, byte[] wanted) {
    for (int i = 0; i <= bytes.length - wanted.length; i++) {
      if (Arrays.equals(bytes, i, i + wanted.length, wanted, 0, wanted.length)) {
        return i;
      }
    }
    throw new AssertionError("not found");
  }
}
