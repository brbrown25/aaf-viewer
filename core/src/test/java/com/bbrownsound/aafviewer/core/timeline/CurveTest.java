package com.bbrownsound.aafviewer.core.timeline;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bbrownsound.aafviewer.core.AafFile;
import com.bbrownsound.aafviewer.core.AafObject;
import com.bbrownsound.aafviewer.core.timeline.Curve.Kind;
import com.bbrownsound.aafviewer.core.timeline.Curve.Point;
import com.bbrownsound.aafviewer.core.timeline.Curve.Shape;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.UnaryOperator;
import org.apache.poi.poifs.filesystem.DirectoryNode;
import org.apache.poi.poifs.filesystem.DocumentEntry;
import org.apache.poi.poifs.filesystem.Entry;
import org.apache.poi.poifs.filesystem.POIFSFileSystem;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class CurveTest {

  private static final Path ROOT = Path.of(System.getProperty("aaf.samples"));
  private static final Path MULTITRACK = ROOT.resolve("opentimelineio/multitrack.aaf");
  private static final Path TRANSITIONS = ROOT.resolve("opentimelineio/transitions.aaf");
  private static final Path CUTS = ROOT.resolve("aaf-sdk/generated/axExample.aaf");

  private static final int DATA = 0x82;
  private static final int FADE_IN_LENGTH = 0x1202;
  private static final int FADE_IN_TYPE = 0x1203;
  private static final int FADE_OUT_LENGTH = 0x1204;
  private static final int FADE_OUT_TYPE = 0x1205;

  private final Path dir;

  CurveTest(@TempDir Path dir) {
    this.dir = dir;
  }

  @Test
  void readsPanThatStaysInTheCentre() throws IOException {
    Curve pan = curves(MULTITRACK, Kind.PAN).getFirst();
    assertEquals(Shape.LINEAR, pan.shape());
    assertEquals(16, pan.points().size());
    assertEquals(481, pan.points().get(1).at(), 1e-6);
    assertEquals("Pan centre", pan.describe(pan.valueAt(1000)));
    assertTrue(pan.source().isA("VaryingValue"));
    assertTrue(pan.points().getFirst().object().isA("ControlPoint"));
  }

  @Test
  void putsPointsInOrder() throws IOException {
    for (Curve pan : curves(TRANSITIONS, Kind.PAN)) {
      List<Double> times = pan.points().stream().map(Point::at).toList();
      assertEquals(times.stream().sorted().toList(), times);
    }
  }

  @Test
  void readsAFixedVolume() throws IOException {
    Curve volume = curves(ROOT.resolve("opentimelineio/2997fps-DFTC.aaf"), Kind.VOLUME).getFirst();
    assertTrue(volume.isFixed());
    assertEquals("Volume 0 dB", volume.describe(volume.valueAt(123)));
    assertTrue(volume.source().isA("ConstantValue"));
  }

  /** The setting for pan becomes the one for volume, so half of the way is now −6 dB. */
  @Test
  void readsAVolumeThatChanges() throws IOException {
    byte[] pan = {0x22, 0x23, (byte) 0x96, (byte) 0xe4, 0x67, 0x22, (byte) 0xd3, 0x11};
    byte[] volume = pan.clone();
    volume[0] = 0x21;
    Path path = change(MULTITRACK, bytes -> replace(bytes, pan, volume));
    assertTrue(curves(path, Kind.PAN).isEmpty());
    Curve curve = curves(path, Kind.VOLUME).getFirst();
    assertFalse(curve.isFixed());
    assertEquals("Volume −6.0 dB", curve.describe(curve.valueAt(0)));
  }

  @Test
  void leavesOutWhatItDoesNotUnderstand() throws IOException {
    byte[] pan = {0x22, 0x23, (byte) 0x96, (byte) 0xe4, 0x67, 0x22, (byte) 0xd3, 0x11};
    byte[] other = pan.clone();
    other[0] = 0x7f;
    Path path = change(MULTITRACK, bytes -> replace(bytes, pan, other));
    assertTrue(curves(path, null).isEmpty());
    // A pan of 1.5 is not between left and right.
    byte[] centre = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putInt(16384).array();
    byte[] tooFar = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putInt(49152).array();
    ByteBuffer.wrap(centre).order(ByteOrder.LITTLE_ENDIAN).putInt(4, 32768);
    ByteBuffer.wrap(tooFar).order(ByteOrder.LITTLE_ENDIAN).putInt(4, 32768);
    path = change(MULTITRACK, bytes -> replace(bytes, centre, tooFar));
    assertTrue(curves(path, null).isEmpty());
  }

  @Test
  void aDissolveNextToAGapIsAFade() throws IOException {
    try (AafFile file = AafFile.open(TRANSITIONS)) {
      List<Block> dissolves =
          blocks(file).stream()
              .filter(b -> b.kind() == Block.Kind.TRANSITION && !b.curves().isEmpty())
              .toList();
      assertEquals(
          List.of(
              List.of(Kind.FADE_IN),
              List.of(Kind.FADE_OUT, Kind.FADE_IN),
              List.of(Kind.FADE_OUT),
              List.of(Kind.FADE_IN),
              List.of(Kind.FADE_OUT)),
          dissolves.stream()
              .limit(5)
              .map(b -> b.curves().stream().map(Curve::kind).toList())
              .toList());
      Block cross = dissolves.get(1);
      double middle = cross.start() + cross.length() / 2.0;
      cross.curves().forEach(c -> assertEquals(0.5, c.valueAt(middle), 1e-6));
      assertEquals("Fade out 100%", cross.curves().getFirst().describe(1));
      double before = cross.curves().getFirst().valueAt(cross.start() - 1.0);
      assertTrue(Double.isNaN(before), "there is no fade outside the transition");
    }
  }

  @Test
  void aDissolveWithoutSettingsGoesAllTheWay() throws IOException {
    Curve in = curves(CUTS, Kind.FADE_IN).getFirst();
    assertEquals(Shape.LINEAR, in.shape());
    assertEquals(0, in.points().getFirst().value());
    assertEquals(1, in.points().getLast().value());
  }

  @Test
  void readsTheFadesOfAClip() throws IOException {
    Path path = withFades(100, 1, 200, 2);
    try (AafFile file = AafFile.open(path)) {
      Block clip =
          blocks(file).stream()
              .filter(b -> b.kind() == Block.Kind.CLIP && b.length() > 300)
              .findFirst()
              .orElseThrow();
      Curve in = clip.curves().get(0);
      assertEquals(Kind.FADE_IN, in.kind());
      assertEquals(Shape.LINEAR, in.shape());
      assertEquals(clip.start(), in.points().getFirst().at());
      assertEquals(0.5, in.valueAt(clip.start() + 50.0), 1e-9);
      assertEquals(clip.object(), in.source());
      Curve out = clip.curves().get(1);
      assertEquals(Kind.FADE_OUT, out.kind());
      assertEquals(Shape.POWER, out.shape());
      double end = (double) clip.start() + clip.length();
      assertEquals(end, out.points().getLast().at());
      assertEquals(Math.sqrt(0.5), out.valueAt(end - 100), 1e-9);
    }
  }

  @Test
  void aClipFadeOfNoKindIsNotAFade() throws IOException {
    List<Curve> fades = curves(withFades(100, 0, 0, 1), null);
    assertTrue(fades.stream().noneMatch(c -> c.source().isA("SourceClip")));
  }

  @Test
  void aFadeOfAnUnknownKindHasALengthAndNoShape() throws IOException {
    Curve in = curves(withFades(Long.MAX_VALUE, 77, 0, 0), Kind.FADE_IN).getFirst();
    assertEquals(Shape.UNKNOWN, in.shape());
    assertEquals("Fade in, shape not known", in.describe(in.valueAt(in.points().get(1).at() / 2)));
  }

  @ParameterizedTest
  @EnumSource(Shape.class)
  void goesFromPointToPoint(Shape shape) {
    Curve curve =
        new Curve(
            Kind.VOLUME,
            shape,
            null,
            List.of(new Point(10, 1, null), new Point(20, 0.01, null), new Point(30, 0.01, null)));
    double expected =
        switch (shape) {
          case STEPS -> 1;
          case LINEAR -> 0.505;
          case LOGARITHMIC -> 0.1;
          case POWER, UNKNOWN -> Double.NaN;
        };
    assertEquals(expected, curve.valueAt(15), 1e-9);
    assertEquals(1, curve.valueAt(0));
    assertEquals(1, curve.valueAt(10));
    assertEquals(0.01, curve.valueAt(20));
    assertEquals(0.01, curve.valueAt(25));
    assertEquals(0.01, curve.valueAt(99));
  }

  @Test
  void saysValuesTheWayEditorsDo() {
    Curve volume = new Curve(Kind.VOLUME, Shape.STEPS, null, List.of(new Point(0, 1, null)));
    assertEquals("Volume +6.0 dB", volume.describe(1.9953));
    assertEquals("Volume −∞ dB", volume.describe(0));
    assertEquals("Volume not known here", volume.describe(Double.NaN));
    Curve pan = new Curve(Kind.PAN, Shape.STEPS, null, volume.points());
    assertEquals("Pan 100% left", pan.describe(0));
    assertEquals("Pan 50% right", pan.describe(0.75));
    assertEquals("Pan not known here", pan.describe(Double.NaN));
  }

  // Files with other settings

  private static List<Curve> curves(Path path, Kind kind) throws IOException {
    try (AafFile file = AafFile.open(path)) {
      return blocks(file).stream()
          .flatMap(b -> b.curves().stream())
          .filter(c -> kind == null || c.kind() == kind)
          .toList();
    }
  }

  /** Every block of the main sequence, with containers before their contents. */
  private static List<Block> blocks(AafFile file) {
    MobIndex mobs = new MobIndex(file);
    List<Block> all = new ArrayList<>();
    AafObject main = mobs.main().orElseThrow();
    Timeline.of(main, mobs).tracks().forEach(t -> t.lane().blocks().forEach(b -> add(b, all)));
    return all;
  }

  private static void add(Block block, List<Block> all) {
    all.add(block);
    block.lanes().forEach(l -> l.blocks().forEach(b -> add(b, all)));
  }

  private Path withFades(long in, int inType, long out, int outType) throws IOException {
    return change(
        CUTS,
        bytes -> bytes,
        clip ->
            append(
                clip,
                List.of(
                    number(FADE_IN_LENGTH, 8, in),
                    number(FADE_IN_TYPE, 1, inType),
                    number(FADE_OUT_LENGTH, 8, out),
                    number(FADE_OUT_TYPE, 1, outType))));
  }

  private record Property(int pid, byte[] data) {}

  private static Property number(int pid, int size, long value) {
    byte[] eight = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putLong(value).array();
    return new Property(pid, Arrays.copyOf(eight, size));
  }

  private Path change(Path sample, UnaryOperator<byte[]> all) throws IOException {
    return change(sample, all, clip -> clip);
  }

  /** Copies a sample with other bytes in the properties of all objects, and of all clips. */
  private Path change(Path sample, UnaryOperator<byte[]> all, UnaryOperator<byte[]> clips)
      throws IOException {
    Path path = Files.createTempFile(dir, "changed", ".aaf");
    try (InputStream in = Files.newInputStream(sample);
        POIFSFileSystem container = new POIFSFileSystem(in);
        var out = Files.newOutputStream(path)) {
      change(container.getRoot(), all, clips);
      container.writeFilesystem(out);
    }
    return path;
  }

  private static void change(
      DirectoryNode folder, UnaryOperator<byte[]> all, UnaryOperator<byte[]> clips)
      throws IOException {
    List<Entry> entries = new ArrayList<>();
    folder.getEntries().forEachRemaining(entries::add);
    for (Entry entry : entries) {
      if (entry instanceof DirectoryNode child) {
        change(child, all, clips);
      } else if (entry instanceof DocumentEntry && entry.getName().equals("properties")) {
        byte[] old;
        try (InputStream in = folder.createDocumentInputStream(entry)) {
          old = in.readAllBytes();
        }
        byte[] changed = all.apply(old);
        // The class of a source clip.
        if (folder.getStorageClsid().toString().contains("0D010101-0101-1100")) {
          changed = clips.apply(changed);
        }
        if (!Arrays.equals(old, changed)) {
          entry.delete();
          folder.createDocument("properties", new ByteArrayInputStream(changed));
        }
      }
    }
  }

  private static byte[] replace(byte[] bytes, byte[] from, byte[] to) {
    byte[] result = bytes.clone();
    for (int i = 0; i + from.length <= result.length; i++) {
      if (Arrays.equals(result, i, i + from.length, from, 0, from.length)) {
        System.arraycopy(to, 0, result, i, to.length);
      }
    }
    return result;
  }

  /** Adds properties to an object: first the index of all of them, then their data. */
  private static byte[] append(byte[] old, List<Property> added) {
    int count = ByteBuffer.wrap(old).order(ByteOrder.LITTLE_ENDIAN).getShort(2);
    int data = 4 + 6 * count;
    int size = added.stream().mapToInt(p -> 6 + p.data().length).sum();
    ByteBuffer all = ByteBuffer.allocate(old.length + size).order(ByteOrder.LITTLE_ENDIAN);
    all.put(old, 0, 2).putShort((short) (count + added.size())).put(old, 4, data - 4);
    added.forEach(p ->
        all.putShort((short) p.pid()).putShort((short) DATA).putShort((short) p.data().length));
    all.put(old, data, old.length - data);
    added.forEach(p -> all.put(p.data()));
    return all.array();
  }
}
