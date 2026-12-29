package com.bbrownsound.aafviewer.core;

import static java.nio.charset.StandardCharsets.UTF_16LE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import org.apache.poi.hpsf.ClassID;
import org.apache.poi.poifs.filesystem.DirectoryEntry;
import org.apache.poi.poifs.filesystem.DirectoryNode;
import org.apache.poi.poifs.filesystem.POIFSFileSystem;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Files made to exhaust the memory or the processor of whoever opens them. */
class HostileFileTest {

  private static final int WEAK_REFERENCE = 0x02;
  private static final int STRONG_REFERENCE_VECTOR = 0x32;
  private static final int DATA = 0x82;
  private static final Duration LIMIT = Duration.ofSeconds(20);

  private final Path dir;

  HostileFileTest(@TempDir Path dir) {
    this.dir = dir;
  }

  private record Property(int pid, int form, byte[] data) {}

  private interface Change {
    void apply(DirectoryNode root) throws IOException;
  }

  @Test
  void refusesFoldersNestedWithoutEnd() throws Exception {
    Path path =
        change(root -> {
          DirectoryEntry folder = root;
          for (int i = 0; i < 4_000; i++) {
            folder = folder.createDirectory("d");
          }
        });
    // A small stack overflows with fewer folders, which keeps the test quick.
    FutureTask<AafFile> open = new FutureTask<>(() -> AafFile.open(path));
    new Thread(null, open, "small-stack", 256 * 1024).start();
    var e = assertThrows(ExecutionException.class, open::get);
    assertInstanceOf(AafFormatException.class, e.getCause());
  }

  @Test
  void readsAListForOnePropertyOnlyAndLimitsTheProblems() throws IOException {
    Path path =
        change(root -> {
          int count = 50_000;
          ByteBuffer index = buffer(12 + 4 * count).putInt(count);
          replace(root, "x index", index.array());
          List<Property> properties = new ArrayList<>();
          for (int i = 0; i < 2000; i++) {
            byte[] name = "x\0".getBytes(UTF_16LE);
            properties.add(new Property(0x9000 + i, STRONG_REFERENCE_VECTOR, name));
          }
          replace(root, "properties", append(read(root, "properties"), properties));
        });
    assertTimeoutPreemptively(
        LIMIT,
        () -> {
          try (AafFile file = AafFile.open(path)) {
            assertEquals(TreeReader.MAX_PROBLEMS, file.problems().size());
          }
        });
  }

  /** Makes every text ten lists of ten lists, and so on, of nothing. */
  @Test
  void stopsDecodingATypeThatHoldsMoreThanItsData() throws IOException {
    Path path =
        change(root -> {
          Map<Auid, DirectoryNode> types = types(root);
          DirectoryNode text = types.remove(BuiltIns.STRING);
          BuiltIns.TYPES.forEach(t -> types.remove(t.id()));
          List.of(BuiltIns.MOB_ID, BuiltIns.RATIONAL, BuiltIns.TIMESTAMP).forEach(types::remove);
          Auid inner = null;
          for (Auid id : types.keySet().stream().limit(12).toList()) {
            if (inner == null) {
              define(types.get(id), 0x020d, List.of());
            } else {
              define(types.get(id), 0x0208, list(10, inner));
            }
            inner = id;
          }
          define(text, 0x0208, list(10, inner));
        });
    assertTimeoutPreemptively(
        LIMIT,
        () -> {
          try (AafFile file = AafFile.open(path)) {
            var name = file.mobs().getFirst().property("Name").orElseThrow().value();
            var raw = assertInstanceOf(AafValue.RawValue.class, name);
            assertEquals("its type holds more values than its data", raw.reason());
          }
        });
  }

  /** Identifiers are shown with the name of what they identify, and here a name is one. */
  @Test
  void readsNamesThatAreMadeOfIdentifiers() throws IOException {
    Path path =
        change(root -> define(types(root).get(BuiltIns.STRING), 0x0208, list(1, BuiltIns.AUID)));
    try (AafFile file = AafFile.open(path)) {
      for (AafObject mob : file.mobs()) {
        mob.property("Name").ifPresent(n -> assertInstanceOf(AafValue.RawValue.class, n.value()));
      }
    }
  }

  /** The folders that hold the definitions of the types, by identifier. */
  private static Map<Auid, DirectoryNode> types(DirectoryNode root) throws IOException {
    DirectoryNode dictionary = (DirectoryNode) root.getEntry("MetaDictionary-1");
    String set = "TypeDefinitions-4";
    ByteBuffer index = ByteBuffer.wrap(read(dictionary, set + " index"));
    index.order(ByteOrder.LITTLE_ENDIAN);
    int count = index.getInt();
    index.position(15);
    Map<Auid, DirectoryNode> types = new LinkedHashMap<>();
    for (int i = 0; i < count; i++) {
      String name = "%s{%x}".formatted(set, index.getInt());
      index.getInt();
      types.put(Auid.read(index), (DirectoryNode) dictionary.getEntry(name));
    }
    return types;
  }

  private static List<Property> list(int count, Auid element) {
    long high = element.uuid().getMostSignificantBits();
    ByteBuffer pointer = buffer(5 + Auid.SIZE).putInt(0).put((byte) Auid.SIZE);
    pointer.putInt((int) (high >>> 32)).putShort((short) (high >>> 16)).putShort((short) high);
    pointer.order(ByteOrder.BIG_ENDIAN).putLong(element.uuid().getLeastSignificantBits());
    return List.of(
        new Property(BuiltIns.FIXED_ARRAY_TYPE, WEAK_REFERENCE, pointer.array()),
        new Property(BuiltIns.FIXED_ARRAY_COUNT, DATA, buffer(4).putInt(count).array()));
  }

  private static void define(DirectoryNode type, int kind, List<Property> properties)
      throws IOException {
    type.setStorageClsid(new ClassID("{" + BuiltIns.metaClass(kind) + "}"));
    replace(type, "properties", append(new byte[] {'L', 0x20, 0, 0}, properties));
  }

  private Path change(Change change) throws IOException {
    Path path = dir.resolve("hostile.aaf");
    try (InputStream in = Files.newInputStream(Samples.generated("CutsOnly"));
        POIFSFileSystem container = new POIFSFileSystem(in);
        var out = Files.newOutputStream(path)) {
      change.apply(container.getRoot());
      container.writeFilesystem(out);
    }
    return path;
  }

  private static byte[] read(DirectoryNode folder, String name) throws IOException {
    try (InputStream in = folder.createDocumentInputStream(name)) {
      return in.readAllBytes();
    }
  }

  private static void replace(DirectoryNode folder, String name, byte[] bytes) throws IOException {
    if (folder.hasEntry(name)) {
      folder.getEntry(name).delete();
    }
    folder.createDocument(name, new ByteArrayInputStream(bytes));
  }

  /** Adds properties to an object: first the index of all of them, then their data. */
  private static byte[] append(byte[] old, List<Property> added) {
    int count =
        Short.toUnsignedInt(ByteBuffer.wrap(old).order(ByteOrder.LITTLE_ENDIAN).getShort(2));
    int data = 4 + 6 * count;
    int size = added.stream().mapToInt(p -> 6 + p.data().length).sum();
    ByteBuffer all = buffer(old.length + size);
    all.put(old, 0, 2).putShort((short) (count + added.size())).put(old, 4, data - 4);
    for (Property p : added) {
      all.putShort((short) p.pid()).putShort((short) p.form()).putShort((short) p.data().length);
    }
    all.put(Arrays.copyOfRange(old, data, old.length));
    added.forEach(p -> all.put(p.data()));
    return all.array();
  }

  private static ByteBuffer buffer(int size) {
    return ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN);
  }
}
