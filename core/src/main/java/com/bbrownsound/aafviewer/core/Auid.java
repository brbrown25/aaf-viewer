package com.bbrownsound.aafviewer.core;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.UUID;

/** The 16-byte identifier AAF gives to every class, property, type and definition. */
public record Auid(UUID uuid) {

  static final int SIZE = 16;

  /** Parses the usual hyphenated form, with or without braces. */
  public static Auid parse(String text) {
    String bare = text.startsWith("{") ? text.substring(1, text.length() - 1) : text;
    return new Auid(UUID.fromString(bare));
  }

  /** Reads an identifier whose first three fields are in the buffer's byte order. */
  static Auid read(ByteBuffer in) {
    long high = Integer.toUnsignedLong(in.getInt()) << 32;
    high |= Short.toUnsignedLong(in.getShort()) << 16;
    high |= Short.toUnsignedLong(in.getShort());
    ByteOrder order = in.order();
    long low = in.order(ByteOrder.BIG_ENDIAN).getLong();
    in.order(order);
    return new Auid(new UUID(high, low));
  }

  @Override
  public String toString() {
    return uuid.toString();
  }
}
