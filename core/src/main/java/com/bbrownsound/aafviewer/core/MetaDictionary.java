package com.bbrownsound.aafviewer.core;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The classes, properties and types that a file describes for itself. */
public final class MetaDictionary {

  private final Map<Auid, ClassDef> classes = new LinkedHashMap<>();
  private final Map<Auid, TypeDef> types = new LinkedHashMap<>();
  private final Map<Integer, PropertyDef> properties = new HashMap<>();

  private MetaDictionary() {
    BuiltIns.CLASSES.forEach(this::add);
    BuiltIns.TYPES.forEach(t -> types.put(t.id(), t));
  }

  static MetaDictionary read(AafObject dictionary) {
    MetaDictionary result = new MetaDictionary();
    for (AafObject type : children(dictionary, BuiltIns.TYPE_DEFINITIONS)) {
      TypeDef def = readType(type);
      result.types.put(def.id(), def);
    }
    Map<Auid, AafObject> pending = new LinkedHashMap<>();
    for (AafObject c : children(dictionary, BuiltIns.CLASS_DEFINITIONS)) {
      pending.put(Auid.parse(c.key()), c);
    }
    for (Auid id : pending.keySet()) {
      result.readClass(id, pending, new HashSet<>());
    }
    return result;
  }

  /** Every class the file describes, and those the dictionary itself is made of. */
  public Collection<ClassDef> classes() {
    return Collections.unmodifiableCollection(classes.values());
  }

  /** The class with the given identifier, or null. */
  public ClassDef classDef(Auid id) {
    return classes.get(id);
  }

  /** The type with the given identifier, or null. */
  public TypeDef typeDef(Auid id) {
    return types.get(id);
  }

  /**
   * What a property refers to, or null when it holds a plain value.
   *
   * @param target the class of the objects
   * @param strong whether the objects belong to the one that has the property
   * @param many whether there can be more than one
   */
  public record Reference(ClassDef target, boolean strong, boolean many) {}

  /** The class of object a property refers to, or null when it does not refer to objects. */
  public Reference reference(PropertyDef property) {
    TypeDef type = types.get(property.type());
    Auid element =
        switch (type) {
          case TypeDef.ListType t -> t.element();
          case TypeDef.SetType t -> t.element();
          case TypeDef.FixedArrayType t -> t.element();
          case null, default -> null;
        };
    boolean many = element != null;
    if (many) {
      type = types.get(element);
    }
    return type instanceof TypeDef.ReferenceType r && classes.get(r.target()) != null
        ? new Reference(classes.get(r.target()), r.strong(), many)
        : null;
  }

  /** The property that a number stands for in objects of a class, or null. */
  PropertyDef propertyDef(Auid classId, int pid) {
    for (ClassDef c = classes.get(classId); c != null; c = c.parent()) {
      for (PropertyDef property : c.properties()) {
        if (property.pid() == pid) {
          return property;
        }
      }
    }
    // Numbers are unique in a file, so this still names properties when the class is unknown.
    return properties.get(pid);
  }

  private void add(ClassDef def) {
    classes.put(def.id(), def);
    def.properties().forEach(p -> properties.put(p.pid(), p));
  }

  private ClassDef readClass(Auid id, Map<Auid, AafObject> pending, Set<Auid> active) {
    AafObject object = pending.get(id);
    ClassDef known = classes.get(id);
    if (known != null || object == null || !active.add(id)) {
      return known;
    }
    Auid parentId = pointer(object, BuiltIns.PARENT_CLASS);
    // A root class names itself as its parent.
    ClassDef parent =
        parentId == null || parentId.equals(id) ? null : readClass(parentId, pending, active);
    List<PropertyDef> own = new ArrayList<>();
    for (AafObject property : children(object, BuiltIns.PROPERTIES)) {
      own.add(
          new PropertyDef(
              (int) number(property, BuiltIns.LOCAL_IDENTIFICATION),
              text(property, BuiltIns.NAME),
              auid(property, BuiltIns.PROPERTY_TYPE),
              number(property, BuiltIns.IS_OPTIONAL) != 0));
    }
    ClassDef def =
        new ClassDef(id, text(object, BuiltIns.NAME), parent, Collections.unmodifiableList(own));
    add(def);
    return def;
  }

  private static TypeDef readType(AafObject object) {
    Auid id = Auid.parse(object.key());
    String name = text(object, BuiltIns.NAME);
    long kind = object.classId().uuid().getMostSignificantBits() >>> 16 & 0xffff;
    return switch ((int) kind) {
      case 0x0204 ->
          new TypeDef.IntegerType(
              id,
              name,
              (int) number(object, BuiltIns.INTEGER_SIZE),
              number(object, BuiltIns.INTEGER_SIGNED) != 0);
      case 0x0205 ->
          new TypeDef.ReferenceType(
              id, name, pointer(object, BuiltIns.STRONG_REFERENCE_CLASS), true);
      case 0x0206 ->
          new TypeDef.ReferenceType(
              id, name, pointer(object, BuiltIns.WEAK_REFERENCE_CLASS), false);
      case 0x0207 ->
          new TypeDef.EnumType(
              id,
              name,
              pointer(object, BuiltIns.ENUM_TYPE),
              texts(object, BuiltIns.ENUM_NAMES),
              numbers(object, BuiltIns.ENUM_VALUES));
      case 0x0208 ->
          new TypeDef.FixedArrayType(
              id,
              name,
              pointer(object, BuiltIns.FIXED_ARRAY_TYPE),
              (int) number(object, BuiltIns.FIXED_ARRAY_COUNT));
      case 0x0209 -> new TypeDef.ListType(id, name, pointer(object, BuiltIns.VARIABLE_ARRAY_TYPE));
      case 0x020a -> new TypeDef.SetType(id, name, pointer(object, BuiltIns.SET_TYPE));
      case 0x020b -> new TypeDef.StringType(id, name, pointer(object, BuiltIns.STRING_TYPE));
      case 0x020d ->
          new TypeDef.RecordType(
              id,
              name,
              texts(object, BuiltIns.RECORD_NAMES),
              pointers(object, BuiltIns.RECORD_TYPES));
      case 0x020e -> new TypeDef.RenameType(id, name, pointer(object, BuiltIns.RENAMED_TYPE));
      case 0x0220 ->
          new TypeDef.ExtendibleEnumType(
              id,
              name,
              texts(object, BuiltIns.EXTENDIBLE_NAMES),
              auids(object, BuiltIns.EXTENDIBLE_VALUES));
      case 0x0221 -> new TypeDef.IndirectType(id, name);
      case 0x0222 -> new TypeDef.OpaqueType(id, name);
      case 0x0223 -> new TypeDef.CharacterType(id, name);
      default -> new TypeDef.StructuralType(id, name);
    };
  }

  // The dictionary cannot be used to decode itself, so these read its few property types directly.

  private static List<AafObject> children(AafObject object, int pid) {
    AafProperty property = object.property(pid);
    return property == null ? List.of() : property.children();
  }

  private static ByteBuffer data(AafObject object, int pid) {
    AafProperty property = object.property(pid);
    return property == null ? ByteBuffer.allocate(0) : property.data();
  }

  private static List<Auid> pointers(AafObject object, int pid) {
    AafProperty property = object.property(pid);
    return property != null && property.content() instanceof AafProperty.Content.Pointers p
        ? p.keys().stream().map(Auid::parse).toList()
        : List.of();
  }

  private static Auid pointer(AafObject object, int pid) {
    List<Auid> all = pointers(object, pid);
    return all.isEmpty() ? null : all.getFirst();
  }

  private static String text(AafObject object, int pid) {
    List<String> all = texts(object, pid);
    return all.isEmpty() ? "Unnamed" : all.getFirst();
  }

  private static List<String> texts(AafObject object, int pid) {
    return splitTexts(TreeReader.readChars(data(object, pid)));
  }

  /** Splits strings that are stored one after another, each with a terminator. */
  static List<String> splitTexts(String all) {
    if (all.isEmpty()) {
      return List.of();
    }
    String body = all.endsWith("\0") ? all.substring(0, all.length() - 1) : all;
    return Arrays.asList(body.split("\0", -1));
  }

  private static Auid auid(AafObject object, int pid) {
    List<Auid> all = auids(object, pid);
    return all.isEmpty() ? null : all.getFirst();
  }

  private static List<Auid> auids(AafObject object, int pid) {
    ByteBuffer in = data(object, pid);
    List<Auid> all = new ArrayList<>();
    while (in.remaining() >= Auid.SIZE) {
      all.add(Auid.read(in));
    }
    return Collections.unmodifiableList(all);
  }

  private static List<Long> numbers(AafObject object, int pid) {
    ByteBuffer in = data(object, pid);
    List<Long> all = new ArrayList<>();
    while (in.remaining() >= Long.BYTES) {
      all.add(in.getLong());
    }
    return Collections.unmodifiableList(all);
  }

  private static long number(AafObject object, int pid) {
    ByteBuffer in = data(object, pid);
    return in.hasRemaining() && in.remaining() <= Long.BYTES
        ? readNumber(in, in.remaining(), false)
        : 0;
  }

  static long readNumber(ByteBuffer in, int size, boolean signed) {
    long value = 0;
    for (int i = 0; i < size; i++) {
      long b = Byte.toUnsignedLong(in.get());
      int place = in.order() == ByteOrder.LITTLE_ENDIAN ? i : size - 1 - i;
      value |= b << (8 * place);
    }
    int unused = Long.SIZE - 8 * size;
    return signed ? value << unused >> unused : value;
  }
}
