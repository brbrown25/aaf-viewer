package com.bbrownsound.aafviewer.core;

import java.util.List;

/** A type from the file's dictionary. Types name each other by identifier. */
public sealed interface TypeDef {

  Auid id();

  String name();

  record IntegerType(Auid id, String name, int size, boolean signed) implements TypeDef {}

  record EnumType(Auid id, String name, Auid element, List<String> names, List<Long> values)
      implements TypeDef {}

  /** An enumeration that vendors can add to, so its values are identifiers and not numbers. */
  record ExtendibleEnumType(Auid id, String name, List<String> names, List<Auid> values)
      implements TypeDef {}

  record FixedArrayType(Auid id, String name, Auid element, int count) implements TypeDef {}

  /** An ordered list of any length. */
  record ListType(Auid id, String name, Auid element) implements TypeDef {}

  /** A collection whose order means nothing. */
  record SetType(Auid id, String name, Auid element) implements TypeDef {}

  record StringType(Auid id, String name, Auid element) implements TypeDef {}

  record CharacterType(Auid id, String name) implements TypeDef {}

  record RecordType(Auid id, String name, List<String> members, List<Auid> types)
      implements TypeDef {}

  record RenameType(Auid id, String name, Auid target) implements TypeDef {}

  /** A value that carries its own type. */
  record IndirectType(Auid id, String name) implements TypeDef {}

  /** Bytes that carry an identifier saying what they are. */
  record OpaqueType(Auid id, String name) implements TypeDef {}

  /**
   * A reference to an object of a class.
   *
   * @param strong whether the object belongs to the one that refers to it
   */
  record ReferenceType(Auid id, String name, Auid target, boolean strong) implements TypeDef {}

  /**
   * Streams and other types without a value of their own. The stored form says how to read these.
   */
  record StructuralType(Auid id, String name) implements TypeDef {}
}
