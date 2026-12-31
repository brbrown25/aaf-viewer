package com.bbrownsound.aafviewer.core.audio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bbrownsound.aafviewer.core.AafFile;
import com.bbrownsound.aafviewer.core.AafFormatException;
import com.bbrownsound.aafviewer.core.AafObject;
import com.bbrownsound.aafviewer.core.AafValue.StreamValue;
import com.bbrownsound.aafviewer.core.Edits;
import com.bbrownsound.aafviewer.core.Samples;
import com.bbrownsound.aafviewer.core.timeline.MobIndex;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.concurrent.CancellationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Finding and reading the sound that clips use. */
class SoundsTest {

  private static final Path EXPORT = Samples.generated("ExportSimpleComposition");

  @Test
  void findsTheSoundThatAClipUses() throws IOException {
    try (AafFile file = AafFile.open(EXPORT);
        Sounds sounds = new Sounds(file, new MobIndex(file))) {
      ClipSound sound = sounds.of(used(file)).orElseThrow();
      assertEquals(
          "Included sound: WAV, 11.025 kHz, 8-bit, mono. You can play it here.", sound.describe());
      assertTrue(sound.isPlayable());
      assertEquals(8965, sound.sound().frames());
      assertSame(sound, sounds.of(used(file)).orElseThrow());
      assertEquals(Optional.empty(), sounds.of(file.header()));
    }
  }

  @Test
  void followsTheStartAndLengthOfTheClip() throws IOException {
    try (AafFile file = AafFile.open(EXPORT)) {
      AafObject clip = used(file);
      // The track of the clip counts 48000 units a second.
      Edits.set(clip, "StartTime", 16_000L);
      Edits.set(clip, "Length", 9600L);
      assertEquals(3675, sound(file, clip).start());
      assertEquals(2205, sound(file, clip).frames());

      // Between the clip and the media there can be a track that counts in frames.
      AafObject master = Edits.all(file, "MasterMob").getFirst().children("Slots").getFirst();
      Edits.setRational(master, "EditRate", 25, 1);
      assertEquals(3675, sound(file, clip).start());

      Edits.set(clip, "Length", Long.MAX_VALUE);
      assertEquals(8965 - 3675, sound(file, clip).frames());
      Edits.set(clip, "StartTime", 40_000_000L);
      assertEquals(
          "Included sound: WAV, 11.025 kHz, 8-bit, mono. It cannot be played here, "
              + "because the part that the clip uses is not in the media.",
          sound(file, clip).describe());
    }
  }

  @Test
  void readsFromAnyPlace() throws IOException {
    try (AafFile file = AafFile.open(EXPORT)) {
      Sound sound = sound(file, used(file)).sound();
      float[] all = new float[9000];
      try (Sound.Reader reader = sound.read(0)) {
        int first = reader.read(all);
        assertEquals(8192, first);
      }
      float[] later = new float[100];
      try (Sound.Reader reader = sound.read(5000)) {
        assertEquals(100, reader.read(later));
        assertEquals(all[5000], later[0]);
        assertEquals(all[5099], later[99]);
      }
      try (Sound.Reader reader = sound.read(8900)) {
        assertEquals(65, reader.read(later));
        assertEquals(-1, reader.read(later));
      }
      // The first bytes of the samples are 74 5d 8c.
      assertEquals((0x5D - 0x80) / 128f, all[1]);
    }
  }

  @Test
  void neverOpensLinkedMedia() throws IOException {
    try (AafFile file = AafFile.open(Samples.MULTITRACK);
        Sounds sounds = new Sounds(file, new MobIndex(file))) {
      List<ClipSound> found =
          Edits.all(file, "SourceClip").stream().flatMap(c -> sounds.of(c).stream()).toList();
      assertFalse(found.isEmpty());
      for (ClipSound sound : found) {
        assertEquals(ClipSound.State.LINKED, sound.state());
        assertTrue(sound.describe().contains("not included in this file"), sound.describe());
        assertFalse(sound.isPlayable());
      }
    }
  }

  @Test
  void explainsMediaThatIsMissingOrTooLarge() throws IOException {
    try (AafFile file = AafFile.open(EXPORT);
        Sounds sounds = new Sounds(file, new MobIndex(file))) {
      AafObject descriptor = Edits.all(file, "WAVEDescriptor").getFirst();
      var large = new StreamValue(3L << 30, () -> new ByteArrayInputStream(new byte[0]));
      assertTrue(
          assertThrows(UnplayableException.class, () -> new Sound(large, descriptor, sounds))
              .getMessage()
              .contains("larger than 2 GB"));
      var broken =
          new StreamValue(
              100,
              () -> {
                throw new IllegalStateException("damaged");
              });
      assertThrows(IOException.class, () -> new Sound(broken, descriptor, sounds));

      Edits.remove(Edits.all(file, "EssenceData").getFirst(), "Data");
      assertTrue(
          sounds.of(used(file)).orElseThrow().describe().endsWith("because its data is missing."));
    }
  }

  @Test
  void aClosedFileIsNotRead() throws IOException {
    try (AafFile file = AafFile.open(EXPORT)) {
      Sounds sounds = new Sounds(file, new MobIndex(file));
      Sound sound = sounds.of(used(file)).orElseThrow().sound();
      Sound.Reader reader = sound.read(0);
      sounds.close();
      assertThrows(IOException.class, () -> reader.read(new float[10]));
      assertThrows(IOException.class, () -> sound.read(0));
      // What was not read is silent.
      assertEquals(0, Peaks.of(sound, () -> false).between(0, 9000));
    }
  }

  @Test
  void peaksFollowTheSound() throws IOException {
    try (AafFile file = AafFile.open(EXPORT)) {
      Sound sound = sound(file, used(file)).sound();
      Peaks peaks = Peaks.of(sound, () -> false);
      float[] samples = new float[27 * 40];
      try (Sound.Reader reader = sound.read(0)) {
        assertEquals(samples.length, reader.read(samples));
      }
      float loudest = 0;
      for (float sample : samples) {
        loudest = Math.max(loudest, Math.abs(sample));
      }
      assertEquals(loudest, peaks.between(0, samples.length), 0.003);
      assertEquals(0, peaks.between(20_000, 30_000));
      assertThrows(CancellationException.class, () -> Peaks.of(sound, () -> true));
    }
  }

  @Test
  void survivesRandomDamage(@TempDir Path dir) throws IOException {
    byte[] original = Files.readAllBytes(EXPORT);
    Random random = new Random(18);
    for (int round = 0; round < 150; round++) {
      byte[] bytes = original.clone();
      for (int i = 0; i < 1 + random.nextInt(60); i++) {
        bytes[512 + random.nextInt(bytes.length - 512)] = (byte) random.nextInt();
      }
      Path damaged = Files.write(dir.resolve("damaged.aaf"), bytes);
      assertTimeoutPreemptively(Duration.ofSeconds(10), () -> readEverySound(damaged));
    }
  }

  @Test
  void leavesTheFileAsItWas(@TempDir Path dir) throws IOException {
    Path copy = Files.copy(EXPORT, dir.resolve("copy.aaf"));
    readEverySound(copy);
    assertEquals(-1, Files.mismatch(EXPORT, copy));
    try (var files = Files.list(dir)) {
      assertEquals(1, files.count());
    }
  }

  private static void readEverySound(Path path) throws IOException {
    try (AafFile file = AafFile.open(path);
        Sounds sounds = new Sounds(file, new MobIndex(file))) {
      for (AafObject clip : Edits.all(file, "SourceClip")) {
        ClipSound sound = sounds.of(clip).orElse(null);
        if (sound != null) {
          assertFalse(sound.describe().isBlank());
          if (sound.isPlayable()) {
            Peaks.of(sound.sound(), () -> false);
          }
        }
      }
    } catch (AafFormatException e) {
      assertFalse(e.getMessage().isBlank());
    }
  }

  /** The clip of the composition. */
  private static AafObject used(AafFile file) {
    AafObject composition = Edits.all(file, "CompositionMob").getFirst();
    return Edits.all(file, "SourceClip").stream()
        .filter(c -> isInside(c, composition))
        .findFirst()
        .orElseThrow();
  }

  private static boolean isInside(AafObject object, AafObject container) {
    AafObject at = object;
    while (at != null && at != container) {
      at = at.parent();
    }
    return at != null;
  }

  private static ClipSound sound(AafFile file, AafObject clip) {
    return new Sounds(file, new MobIndex(file)).of(clip).orElseThrow();
  }
}
