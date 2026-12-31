package com.bbrownsound.aafviewer.core;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Changes objects of an open file in memory, to make files with one thing wrong. */
public final class Edits {

  private static final String UNKNOWN = "11111111-2222-3333-4444-555555555555";

  private Edits() {}

  /** Every object under the header of a class, or of one that extends it, in file order. */
  public static List<AafObject> all(AafFile file, String className) {
    List<AafObject> found = new ArrayList<>();
    collect(file.header(), className, found);
    return found;
  }

  private static void collect(AafObject object, String className, List<AafObject> found) {
    if (object.isA(className)) {
      found.add(object);
    }
    object.properties().forEach(p -> p.children().forEach(c -> collect(c, className, found)));
  }

  public static void remove(AafObject object, String name) {
    object.setProperties(object.properties().stream().filter(p -> !p.name().equals(name)).toList());
  }

  /** Stores a whole number of eight bytes, such as a length or a position. */
  public static void set(AafObject object, String name, long value) {
    set(object, name, bytes(Long.BYTES).putLong(value));
  }

  /** Stores a whole number of four bytes, such as the number of a track. */
  public static void set(AafObject object, String name, int value) {
    set(object, name, bytes(Integer.BYTES).putInt(value));
  }

  public static void setRational(AafObject object, String name, int numerator, int denominator) {
    set(object, name, bytes(2 * Integer.BYTES).putInt(numerator).putInt(denominator));
  }

  /** Points at a mob that does not exist. */
  public static void setUnknownMob(AafObject object, String name) {
    byte[] id = new byte[32];
    Arrays.fill(id, (byte) 7);
    set(object, name, ByteBuffer.wrap(id));
  }

  /** Stores fewer bytes than any number has. */
  public static void cutShort(AafObject object, String name) {
    set(object, name, ByteBuffer.wrap(new byte[] {1, 2, 3}));
  }

  public static void copy(AafObject from, AafObject to, String name) {
    set(to, name, ByteBuffer.wrap(from.property(name).orElseThrow().bytes()));
  }

  /** Makes a reference lead to something that is not in the file. */
  public static void breakReference(AafObject object, String name) {
    AafProperty old = object.property(name).orElseThrow();
    int tag = ((AafProperty.Content.Pointers) old.content()).tag();
    replace(object, old, old.bytes(), new AafProperty.Content.Pointers(tag, List.of(UNKNOWN)));
  }

  /** Adds an object of a class that the file does not describe. */
  public static void addUnknownObject(AafObject parent, String name) {
    AafProperty old = parent.property(name).orElseThrow();
    List<AafObject> children = new ArrayList<>(old.children());
    children.add(new AafObject(parent.file(), Auid.parse(UNKNOWN), parent, null));
    replace(parent, old, old.bytes(), new AafProperty.Content.Owned(children));
  }

  private static void set(AafObject object, String name, ByteBuffer data) {
    AafProperty old = object.property(name).orElseThrow();
    replace(object, old, data.array(), old.content());
  }

  private static void replace(
      AafObject object, AafProperty old, byte[] data, AafProperty.Content content) {
    AafProperty changed =
        new AafProperty(object, old.pid(), old.form(), data, ByteOrder.LITTLE_ENDIAN, content);
    object.setProperties(object.properties().stream().map(p -> p == old ? changed : p).toList());
  }

  private static ByteBuffer bytes(int size) {
    return ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN);
  }
}
