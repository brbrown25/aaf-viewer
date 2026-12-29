package com.bbrownsound.aafviewer.core;

import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** A decoded property value. {@code toString} gives a short text for display. */
public sealed interface AafValue {

  /** A whole number. Unsigned 64-bit values above the signed range show correctly as text. */
  record IntegerValue(long value, boolean signed) implements AafValue {
    @Override
    public String toString() {
      return signed ? Long.toString(value) : Long.toUnsignedString(value);
    }
  }

  /**
   * One of a fixed list of named numbers. AAF's booleans are stored this way too.
   *
   * @param name the name, or null when the file's list has no name for the number
   */
  record EnumValue(String name, long value) implements AafValue {
    /** Whether this is the name AAF gives to a true boolean. */
    public boolean isTrue() {
      return "True".equals(name);
    }

    @Override
    public String toString() {
      return name == null ? Long.toString(value) : name;
    }
  }

  /** Text. */
  record TextValue(String text) implements AafValue {
    @Override
    public String toString() {
      return '"' + text + '"';
    }
  }

  /**
   * An identifier.
   *
   * @param name what the identifier stands for, or null when it is not known
   */
  record AuidValue(Auid id, String name) implements AafValue {
    @Override
    public String toString() {
      return name == null ? id.toString() : name;
    }
  }

  /**
   * A choice from a list that vendors can add to, which is why it is an identifier.
   *
   * @param name the name, or null when the file's list has no name for the identifier
   */
  record ExtendibleEnumValue(Auid id, String name) implements AafValue {
    @Override
    public String toString() {
      return name == null ? id.toString() : name;
    }
  }

  /** The identifier of a mob. */
  record MobIdValue(MobId id) implements AafValue {
    @Override
    public String toString() {
      return id.toString();
    }
  }

  /** A fraction, such as an edit rate of 30000/1001. */
  record RationalValue(int numerator, int denominator) implements AafValue {
    /** The value as a decimal, or NaN when the denominator is zero. */
    public double toDouble() {
      return denominator == 0 ? Double.NaN : (double) numerator / denominator;
    }

    @Override
    public String toString() {
      return numerator + "/" + denominator;
    }
  }

  /**
   * A date and time in UTC. The fields are kept as stored, because files do contain impossible
   * dates such as month 0.
   */
  record TimestampValue(
      int year, int month, int day, int hour, int minute, int second, int hundredths)
      implements AafValue {
    @Override
    public String toString() {
      return "%04d-%02d-%02d %02d:%02d:%02d.%02d UTC"
          .formatted(year, month, day, hour, minute, second, hundredths);
    }
  }

  /** Named fields, in order. */
  record RecordValue(Map<String, AafValue> fields) implements AafValue {
    @Override
    public String toString() {
      return fields.entrySet().stream()
          .map(e -> e.getKey() + ": " + e.getValue())
          .collect(Collectors.joining(", ", "{", "}"));
    }
  }

  /** A list or set of values. */
  record ListValue(List<AafValue> items) implements AafValue {
    @Override
    public String toString() {
      return items.stream().map(AafValue::toString).collect(Collectors.joining(", ", "[", "]"));
    }
  }

  /** Objects the property owns. */
  record OwnedObjects(List<AafObject> objects) implements AafValue {
    @Override
    public String toString() {
      return objects.size() == 1
          ? objects.getFirst().toString()
          : "%d objects".formatted(objects.size());
    }
  }

  /** Pointers to objects that are owned elsewhere. */
  record References(List<Reference> targets) implements AafValue {
    @Override
    public String toString() {
      return targets.stream().map(Reference::toString).collect(Collectors.joining(", "));
    }
  }

  /**
   * One pointer to an object.
   *
   * @param key the identifier of the target, in text form
   * @param target the object, or null when the file does not contain it
   */
  record Reference(String key, AafObject target) {
    @Override
    public String toString() {
      return target == null ? key : target.toString();
    }
  }

  /** A value whose type the file does not describe, or whose bytes do not fit the type. */
  record RawValue(byte[] bytes, String reason) implements AafValue {
    @Override
    public boolean equals(Object other) {
      return other instanceof RawValue raw
          && Arrays.equals(bytes, raw.bytes)
          && reason.equals(raw.reason);
    }

    @Override
    public int hashCode() {
      return 31 * Arrays.hashCode(bytes) + reason.hashCode();
    }

    @Override
    public String toString() {
      return shorten(bytes);
    }
  }

  /**
   * Bytes that only the application that wrote them is meant to understand.
   *
   * @param key says what the bytes are, to those who know
   */
  record OpaqueValue(Auid key, byte[] bytes) implements AafValue {
    @Override
    public boolean equals(Object other) {
      return other instanceof OpaqueValue opaque
          && key.equals(opaque.key)
          && Arrays.equals(bytes, opaque.bytes);
    }

    @Override
    public int hashCode() {
      return 31 * Arrays.hashCode(bytes) + key.hashCode();
    }

    @Override
    public String toString() {
      return "%s, private to %s".formatted(shorten(bytes), key);
    }
  }

  /** Data kept in its own stream, such as embedded audio or video. */
  record StreamValue(long size, Source source) implements AafValue {
    /** Opens the data. Works only while the file is open. */
    public InputStream open() throws IOException {
      return source.open();
    }

    @Override
    public String toString() {
      return "%d bytes of data".formatted(size);
    }
  }

  private static String shorten(byte[] bytes) {
    int shown = Math.min(32, bytes.length);
    String hex = HexFormat.of().formatHex(bytes, 0, shown);
    return "%d bytes: %s%s".formatted(bytes.length, hex, bytes.length > shown ? "…" : "");
  }

  /** Opens a stream. */
  @FunctionalInterface
  interface Source {
    InputStream open() throws IOException;
  }
}
