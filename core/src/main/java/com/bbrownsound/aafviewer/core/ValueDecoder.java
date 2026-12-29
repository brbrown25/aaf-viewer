package com.bbrownsound.aafviewer.core;

import java.io.IOException;
import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Turns the stored bytes of one property into a value, using the types in the file's dictionary.
 */
final class ValueDecoder {

  /** A damaged file can define a type in terms of itself. No real type nests this deeply. */
  private static final int MAX_DEPTH = 32;

  /** Each byte can be part of a few nested values, and a value can be empty. */
  private static final int STEPS_PER_BYTE = 32;

  private static final int EXTRA_STEPS = 1000;

  private final AafFile file;
  private long stepsLeft;

  ValueDecoder(AafFile file) {
    this.file = file;
  }

  AafValue decode(AafProperty property) {
    return switch (property.content()) {
      case AafProperty.Content.Owned owned -> new AafValue.OwnedObjects(owned.objects());
      case AafProperty.Content.Stream stream -> stream.stream();
      case AafProperty.Content.Pointers pointers ->
          new AafValue.References(
              pointers.keys().stream()
                  .map(k -> new AafValue.Reference(k, file.resolve(pointers.tag(), k)))
                  .toList());
      case AafProperty.Content.Inline ignored -> decodeInline(property);
    };
  }

  private AafValue decodeInline(AafProperty property) {
    if (property.form() != StoredForm.DATA) {
      return new AafValue.RawValue(property.bytes(), "stored in a form that could not be read");
    }
    PropertyDef definition = property.definition().orElse(null);
    if (definition == null) {
      return new AafValue.RawValue(property.bytes(), "not described in this file");
    }
    try {
      ByteBuffer in = property.data();
      stepsLeft = EXTRA_STEPS + (long) STEPS_PER_BYTE * in.remaining();
      AafValue value = decode(definition.type(), in, 0);
      if (in.hasRemaining()) {
        return new AafValue.RawValue(property.bytes(), "longer than its type");
      }
      return property.pid() == BuiltIns.DEFINITION_IDENTIFICATION
              && value instanceof AafValue.AuidValue auid
          ? new AafValue.AuidValue(auid.id(), null)
          : value;
    } catch (IOException e) {
      return new AafValue.RawValue(property.bytes(), e.getMessage());
    } catch (BufferUnderflowException e) {
      return new AafValue.RawValue(property.bytes(), "shorter than its type");
    }
  }

  private AafValue decode(Auid typeId, ByteBuffer in, int depth) throws IOException {
    if (depth > MAX_DEPTH) {
      throw new IOException("its type is defined in terms of itself");
    }
    // Types that hold many empty values, inside each other, would otherwise never finish.
    if (--stepsLeft < 0) {
      throw new IOException("its type holds more values than its data");
    }
    if (BuiltIns.AUID.equals(typeId)) {
      Auid id = Auid.read(in);
      return new AafValue.AuidValue(id, file.definitionName(id.toString()));
    }
    if (BuiltIns.MOB_ID.equals(typeId)) {
      return new AafValue.MobIdValue(MobId.read(in));
    }
    if (BuiltIns.RATIONAL.equals(typeId)) {
      return new AafValue.RationalValue(in.getInt(), in.getInt());
    }
    if (BuiltIns.TIMESTAMP.equals(typeId)) {
      return new AafValue.TimestampValue(
          in.getShort(), in.get(), in.get(), in.get(), in.get(), in.get(), in.get());
    }
    return switch (file.dictionary().typeDef(typeId)) {
      case TypeDef.IntegerType t -> integer(t, in);
      case TypeDef.EnumType t -> enumeration(t, in, depth);
      case TypeDef.ExtendibleEnumType t -> {
        Auid id = Auid.read(in);
        int at = t.values().indexOf(id);
        yield new AafValue.ExtendibleEnumValue(
            id, at < 0 || at >= t.names().size() ? null : t.names().get(at));
      }
      case TypeDef.CharacterType t -> new AafValue.TextValue(String.valueOf(in.getChar()));
      case TypeDef.StringType t -> string(t, in);
      case TypeDef.RenameType t -> decode(t.target(), in, depth + 1);
      case TypeDef.FixedArrayType t -> {
        // Each element takes at least one byte, so a larger count is a damaged one.
        if (t.count() < 0 || t.count() > in.remaining()) {
          throw new BufferUnderflowException();
        }
        List<AafValue> items = new ArrayList<>();
        for (int i = 0; i < t.count(); i++) {
          items.add(decode(t.element(), in, depth + 1));
        }
        yield new AafValue.ListValue(Collections.unmodifiableList(items));
      }
      case TypeDef.ListType t -> list(t.element(), in, depth);
      case TypeDef.SetType t -> list(t.element(), in, depth);
      case TypeDef.RecordType t -> {
        Map<String, AafValue> fields = new LinkedHashMap<>();
        for (int i = 0; i < Math.min(t.members().size(), t.types().size()); i++) {
          fields.put(t.members().get(i), decode(t.types().get(i), in, depth + 1));
        }
        yield new AafValue.RecordValue(Collections.unmodifiableMap(fields));
      }
      case TypeDef.IndirectType t -> indirect(in, depth);
      case TypeDef.OpaqueType t -> opaque(in);
      case TypeDef.ReferenceType t -> throw new IOException("a " + t.name() + " stored as data");
      case TypeDef.StructuralType t -> throw new IOException("a " + t.name() + " stored as data");
      case null -> throw new IOException("its type is not described in this file");
    };
  }

  private static AafValue integer(TypeDef.IntegerType type, ByteBuffer in) throws IOException {
    if (type.size() < 1 || type.size() > Long.BYTES) {
      throw new IOException("an integer of %d bytes".formatted(type.size()));
    }
    return new AafValue.IntegerValue(
        MetaDictionary.readNumber(in, type.size(), type.signed()), type.signed());
  }

  private AafValue enumeration(TypeDef.EnumType type, ByteBuffer in, int depth) throws IOException {
    if (!(decode(type.element(), in, depth + 1) instanceof AafValue.IntegerValue number)) {
      throw new IOException("an enumeration that is not a number");
    }
    int at = type.values().indexOf(number.value());
    return new AafValue.EnumValue(
        at < 0 || at >= type.names().size() ? null : type.names().get(at), number.value());
  }

  private AafValue string(TypeDef.StringType type, ByteBuffer in) {
    boolean narrow =
        file.dictionary().typeDef(type.element()) instanceof TypeDef.IntegerType unit
            && unit.size() == 1;
    String text =
        narrow ? StandardCharsets.ISO_8859_1.decode(in).toString() : TreeReader.readChars(in);
    return new AafValue.TextValue(TreeReader.untilTerminator(text));
  }

  private AafValue list(Auid element, ByteBuffer in, int depth) throws IOException {
    List<AafValue> items = new ArrayList<>();
    // AAF declares a list of strings as a list of characters, with a terminator after each string.
    TypeDef type = file.dictionary().typeDef(element);
    if (type instanceof TypeDef.StringType || type instanceof TypeDef.CharacterType) {
      for (String text : MetaDictionary.splitTexts(TreeReader.readChars(in))) {
        items.add(new AafValue.TextValue(text));
      }
      return new AafValue.ListValue(Collections.unmodifiableList(items));
    }
    while (in.hasRemaining()) {
      int before = in.position();
      items.add(decode(element, in, depth + 1));
      if (in.position() == before) {
        throw new IOException("a list of empty elements");
      }
    }
    return new AafValue.ListValue(Collections.unmodifiableList(items));
  }

  /** A byte order mark, then an identifier, then bytes to the end. */
  private static AafValue opaque(ByteBuffer in) throws IOException {
    ByteOrder outer = in.order();
    in.order(TreeReader.byteOrder(in.get()));
    Auid key = Auid.read(in);
    in.order(outer);
    byte[] bytes = new byte[in.remaining()];
    in.get(bytes);
    return new AafValue.OpaqueValue(key, bytes);
  }

  /** A byte order mark, then the identifier of a type, then a value of that type. */
  private AafValue indirect(ByteBuffer in, int depth) throws IOException {
    ByteOrder outer = in.order();
    in.order(TreeReader.byteOrder(in.get()));
    try {
      return decode(Auid.read(in), in, depth + 1);
    } finally {
      in.order(outer);
    }
  }
}
