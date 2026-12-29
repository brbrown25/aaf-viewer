package com.bbrownsound.aafviewer.core;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.List;
import java.util.Optional;

/** One property of an object. The value is decoded the first time it is asked for. */
public final class AafProperty {

  private final AafObject owner;
  private final int pid;
  private final StoredForm form;
  private final byte[] data;
  private final ByteOrder order;
  private final Content content;
  private AafValue value;

  /** What a property holds besides its own bytes. */
  sealed interface Content {
    /** Nothing: the bytes are the value. */
    record Inline() implements Content {}

    record Owned(List<AafObject> objects) implements Content {}

    /** Pointers into the set that the file's reference table lists under {@code tag}. */
    record Pointers(int tag, List<String> keys) implements Content {}

    record Stream(AafValue.StreamValue stream) implements Content {}
  }

  AafProperty(
      AafObject owner, int pid, StoredForm form, byte[] data, ByteOrder order, Content content) {
    this.owner = owner;
    this.pid = pid;
    this.form = form;
    this.data = data;
    this.order = order;
    this.content = content;
  }

  AafObject owner() {
    return owner;
  }

  /** The number that stands for the property inside this file. */
  public int pid() {
    return pid;
  }

  public StoredForm form() {
    return form;
  }

  Content content() {
    return content;
  }

  ByteBuffer data() {
    return ByteBuffer.wrap(data).order(order);
  }

  byte[] bytes() {
    return data.clone();
  }

  /** The property's definition, or empty when the file's dictionary does not describe it. */
  public Optional<PropertyDef> definition() {
    return Optional.ofNullable(owner.file().dictionary().propertyDef(owner.classId(), pid));
  }

  /** The property name, or its number in hex when it has no name in this file. */
  public String name() {
    return definition().map(PropertyDef::name).orElseGet(() -> "0x%04x".formatted(pid));
  }

  /** The name of the property's type, or empty when the file does not describe it. */
  public Optional<String> typeName() {
    return definition().map(d -> owner.file().dictionary().typeDef(d.type())).map(TypeDef::name);
  }

  /** The objects this property owns; empty unless it is a strong reference. */
  public List<AafObject> children() {
    return content instanceof Content.Owned owned ? owned.objects() : List.of();
  }

  /** The decoded value. Bytes that cannot be decoded come back as a raw value, not an error. */
  public AafValue value() {
    if (value == null) {
      value = new ValueDecoder(owner.file()).decode(this);
    }
    return value;
  }

  @Override
  public String toString() {
    return name() + ": " + value();
  }
}
