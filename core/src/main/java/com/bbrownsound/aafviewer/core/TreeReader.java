package com.bbrownsound.aafviewer.core;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import org.apache.poi.poifs.filesystem.DirectoryNode;
import org.apache.poi.poifs.filesystem.DocumentEntry;
import org.apache.poi.poifs.filesystem.DocumentInputStream;
import org.apache.poi.poifs.filesystem.Entry;

/**
 * Reads the object tree. Each object is a directory. Its {@code properties} stream lists the
 * property values, and the objects it owns are directories inside it.
 *
 * <p>Files come from many applications and get damaged in transit, so anything unreadable is
 * recorded as a problem and skipped.
 */
final class TreeReader {

  private static final String PROPERTIES = "properties";
  private static final String REFERENCED_PROPERTIES = "referenced properties";
  private static final byte LITTLE_ENDIAN_MARK = 'L';
  private static final byte BIG_ENDIAN_MARK = 'B';

  /** Far deeper than real projects nest, and shallow enough not to overflow the stack. */
  private static final int MAX_DEPTH = 400;

  /** Enough to show what is wrong. A hostile file could otherwise fill the memory with these. */
  static final int MAX_PROBLEMS = 1000;

  private final AafFile file;
  private final List<String> problems = new ArrayList<>();
  private final Set<Entry> seen = Collections.newSetFromMap(new IdentityHashMap<>());

  TreeReader(AafFile file) {
    this.file = file;
  }

  List<String> problems() {
    return problems;
  }

  AafObject readTree(DirectoryNode root) {
    return readObject(root, null, null, 0);
  }

  /** The table that weak references use to say which set they point into. */
  List<List<Integer>> readReferencePaths(DirectoryNode root) {
    List<List<Integer>> paths = new ArrayList<>();
    try {
      ByteBuffer in = ByteBuffer.wrap(readStream(root, REFERENCED_PROPERTIES));
      in.order(byteOrder(in.get()));
      int count = Short.toUnsignedInt(in.getShort());
      if (count > 0) {
        in.getInt(); // The number of entries in all paths together, which the terminators imply.
      }
      for (int i = 0; i < count; i++) {
        List<Integer> path = new ArrayList<>();
        for (int pid = in.getShort(); pid != 0; pid = in.getShort()) {
          path.add(pid & 0xffff);
        }
        paths.add(path);
      }
    } catch (IOException | BufferUnderflowException e) {
      report("The table of references is unreadable, so some links are missing: " + e);
    }
    return paths;
  }

  private AafObject readObject(DirectoryNode dir, AafObject parent, String key, int depth) {
    Auid classId = Auid.parse(dir.getStorageClsid().toString());
    AafObject object = new AafObject(file, classId, parent, key);
    List<AafProperty> properties = new ArrayList<>();
    try {
      ByteBuffer in = ByteBuffer.wrap(readStream(dir, PROPERTIES));
      in.order(byteOrder(in.get()));
      in.get(); // Format version.
      int count = Short.toUnsignedInt(in.getShort());
      ByteBuffer index = in.slice(in.position(), count * 6).order(in.order());
      in.position(in.position() + count * 6);
      for (int i = 0; i < count; i++) {
        int pid = Short.toUnsignedInt(index.getShort());
        StoredForm form = StoredForm.of(Short.toUnsignedInt(index.getShort()));
        byte[] data = new byte[Short.toUnsignedInt(index.getShort())];
        in.get(data);
        properties.add(readProperty(dir, object, pid, form, data, in.order(), depth));
      }
    } catch (IOException | BufferUnderflowException | IndexOutOfBoundsException e) {
      problem(dir, "its property list is damaged", e);
    }
    object.setProperties(properties);
    return object;
  }

  private AafProperty readProperty(
      DirectoryNode dir,
      AafObject owner,
      int pid,
      StoredForm form,
      byte[] data,
      ByteOrder order,
      int depth) {
    AafProperty.Content content = new AafProperty.Content.Inline();
    try {
      ByteBuffer in = ByteBuffer.wrap(data).order(order);
      content =
          switch (form) {
            case STRONG_REFERENCE ->
                new AafProperty.Content.Owned(
                    readChildren(dir, owner, List.of(new Child(storedName(in), null)), depth));
            case STRONG_REFERENCE_VECTOR ->
                new AafProperty.Content.Owned(
                    readChildren(dir, owner, vectorIndex(dir, storedName(in), order), depth));
            case STRONG_REFERENCE_SET ->
                new AafProperty.Content.Owned(
                    readChildren(dir, owner, setIndex(dir, storedName(in), order), depth));
            case WEAK_REFERENCE -> {
              int tag = Short.toUnsignedInt(in.getShort());
              in.getShort(); // The property that holds the key, which is always the identifier.
              yield new AafProperty.Content.Pointers(tag, List.of(readKey(in, in.get())));
            }
            case WEAK_REFERENCE_VECTOR, WEAK_REFERENCE_SET -> weakIndex(dir, storedName(in), order);
            case DATA_STREAM -> {
              in.get(); // The byte order of the stream's elements.
              yield new AafProperty.Content.Stream(stream(dir, storedName(in)));
            }
            case DATA, UNKNOWN -> content;
          };
    } catch (IOException | BufferUnderflowException e) {
      problem(dir, "property 0x%04x is damaged".formatted(pid), e);
    }
    return new AafProperty(owner, pid, form, data, order, content);
  }

  /** An owned object: the directory it is in, and its identifier if it belongs to a set. */
  private record Child(String directory, String key) {}

  private List<AafObject> readChildren(
      DirectoryNode dir, AafObject owner, List<Child> children, int depth) {
    List<AafObject> objects = new ArrayList<>();
    for (Child child : children) {
      if (!dir.hasEntry(child.directory())) {
        report("%s: %s is missing".formatted(describe(dir), child.directory()));
      } else if (depth >= MAX_DEPTH) {
        report("%s: nested too deeply, so the rest is skipped".formatted(describe(dir)));
      } else {
        try {
          if (dir.getEntry(child.directory()) instanceof DirectoryNode node && seen.add(node)) {
            objects.add(readObject(node, owner, child.key(), depth + 1));
          } else {
            report(
                "%s: %s is not an object of its own".formatted(describe(dir), child.directory()));
          }
        } catch (FileNotFoundException e) {
          problem(dir, child.directory() + " is missing", e);
        }
      }
    }
    return Collections.unmodifiableList(objects);
  }

  private List<Child> vectorIndex(DirectoryNode dir, String name, ByteOrder order)
      throws IOException {
    ByteBuffer in = ByteBuffer.wrap(readIndex(dir, name)).order(order);
    int count = in.getInt();
    in.getInt(); // First free key.
    in.getInt(); // Last free key.
    List<Child> children = new ArrayList<>();
    for (int i = 0; i < count; i++) {
      children.add(new Child(elementName(name, in.getInt()), null));
    }
    return children;
  }

  private List<Child> setIndex(DirectoryNode dir, String name, ByteOrder order) throws IOException {
    ByteBuffer in = ByteBuffer.wrap(readIndex(dir, name)).order(order);
    int count = in.getInt();
    in.getInt(); // First free key.
    in.getInt(); // Last free key.
    in.getShort(); // The property that holds the key.
    int keySize = in.get();
    List<Child> children = new ArrayList<>();
    for (int i = 0; i < count; i++) {
      String directory = elementName(name, in.getInt());
      in.getInt(); // Reference count.
      children.add(new Child(directory, readKey(in, keySize)));
    }
    return children;
  }

  private AafProperty.Content.Pointers weakIndex(DirectoryNode dir, String name, ByteOrder order)
      throws IOException {
    ByteBuffer in = ByteBuffer.wrap(readIndex(dir, name)).order(order);
    int count = in.getInt();
    int tag = Short.toUnsignedInt(in.getShort());
    in.getShort(); // The property that holds the key.
    int keySize = in.get();
    List<String> keys = new ArrayList<>();
    for (int i = 0; i < count; i++) {
      keys.add(readKey(in, keySize));
    }
    return new AafProperty.Content.Pointers(tag, Collections.unmodifiableList(keys));
  }

  private static String readKey(ByteBuffer in, int size) throws IOException {
    return switch (size) {
      case Auid.SIZE -> Auid.read(in).toString();
      case MobId.SIZE -> MobId.read(in).toString();
      default -> throw new IOException("unexpected key size " + size);
    };
  }

  private static AafValue.StreamValue stream(DirectoryNode dir, String name) throws IOException {
    if (dir.hasEntry(name) && dir.getEntry(name) instanceof DocumentEntry entry) {
      // POI keeps the size in 32 bits, so it turns negative above 2 GB.
      long size = Integer.toUnsignedLong(entry.getSize());
      return new AafValue.StreamValue(size, () -> open(entry));
    }
    throw new FileNotFoundException(name);
  }

  private static InputStream open(DocumentEntry entry) throws IOException {
    if (entry.getSize() < 0) {
      throw new IOException("Reading media of more than 2 GB is not supported.");
    }
    return new DocumentInputStream(entry);
  }

  /**
   * Reads the list of what a collection holds. Each list belongs to one property. Reading it for
   * more would let a small file ask for unlimited memory.
   */
  private byte[] readIndex(DirectoryNode dir, String name) throws IOException {
    String index = name + " index";
    if (dir.hasEntry(index) && !seen.add(dir.getEntry(index))) {
      throw new IOException(index + " is used more than once");
    }
    return readStream(dir, index);
  }

  private static byte[] readStream(DirectoryNode dir, String name) throws IOException {
    try (InputStream in = stream(dir, name).open()) {
      return in.readAllBytes();
    }
  }

  private static String elementName(String collection, int localKey) {
    return "%s{%x}".formatted(collection, localKey);
  }

  /** The name of a directory or stream, stored as UTF-16 with a terminator. */
  private static String storedName(ByteBuffer in) {
    return untilTerminator(readChars(in));
  }

  /**
   * Reads the rest of the buffer as UTF-16. Malformed text is kept as it is, so that a name still
   * matches its other uses.
   */
  static String readChars(ByteBuffer in) {
    String text = in.asCharBuffer().toString();
    in.position(in.limit());
    return text;
  }

  static String untilTerminator(String text) {
    int end = text.indexOf('\0');
    return end < 0 ? text : text.substring(0, end);
  }

  static ByteOrder byteOrder(byte mark) throws IOException {
    return switch (mark) {
      case LITTLE_ENDIAN_MARK -> ByteOrder.LITTLE_ENDIAN;
      case BIG_ENDIAN_MARK -> ByteOrder.BIG_ENDIAN;
      default -> throw new IOException("unknown byte order mark " + mark);
    };
  }

  private void problem(DirectoryNode dir, String what, Exception cause) {
    report("%s: %s (%s)".formatted(describe(dir), what, cause));
  }

  private void report(String problem) {
    if (problems.size() < MAX_PROBLEMS) {
      problems.add(problem);
    }
  }

  private static String describe(Entry entry) {
    return entry.getParent() == null
        ? "/"
        : describe(entry.getParent()).replaceAll("/$", "") + "/" + entry.getName();
  }
}
