package com.bbrownsound.aafviewer.core;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The few definitions a reader must know in advance: those needed to read the dictionary, which
 * describes everything else. The numbers are fixed by the AAF specification.
 */
final class BuiltIns {

  static final int META_DICTIONARY = 0x0001;
  static final int HEADER = 0x0002;
  static final int CLASS_DEFINITIONS = 0x0003;
  static final int TYPE_DEFINITIONS = 0x0004;
  static final int NAME = 0x0006;
  static final int PARENT_CLASS = 0x0008;
  static final int PROPERTIES = 0x0009;
  static final int PROPERTY_TYPE = 0x000b;
  static final int IS_OPTIONAL = 0x000c;
  static final int LOCAL_IDENTIFICATION = 0x000d;
  static final int INTEGER_SIZE = 0x000f;
  static final int INTEGER_SIGNED = 0x0010;
  static final int STRONG_REFERENCE_CLASS = 0x0011;
  static final int WEAK_REFERENCE_CLASS = 0x0012;
  static final int ENUM_TYPE = 0x0014;
  static final int ENUM_NAMES = 0x0015;
  static final int ENUM_VALUES = 0x0016;
  static final int FIXED_ARRAY_TYPE = 0x0017;
  static final int FIXED_ARRAY_COUNT = 0x0018;
  static final int VARIABLE_ARRAY_TYPE = 0x0019;
  static final int SET_TYPE = 0x001a;
  static final int STRING_TYPE = 0x001b;
  static final int RECORD_TYPES = 0x001c;
  static final int RECORD_NAMES = 0x001d;
  static final int RENAMED_TYPE = 0x001e;
  static final int EXTENDIBLE_NAMES = 0x001f;
  static final int EXTENDIBLE_VALUES = 0x0020;

  /** The identifier of every definition object, which needs no name lookup of its own. */
  static final int DEFINITION_IDENTIFICATION = 0x1b01;

  static final Auid UINT8 = type(0x01010100);
  static final Auid UINT16 = type(0x01010200);
  static final Auid UINT32 = type(0x01010300);
  static final Auid INT64 = type(0x01010800);
  static final Auid AUID = type(0x01030100);
  static final Auid MOB_ID = type(0x01030200);
  static final Auid BOOLEAN = type(0x01040100);
  static final Auid CHARACTER = type(0x01100100);
  static final Auid STRING = type(0x01100200);
  static final Auid RATIONAL = type(0x03010100);
  static final Auid TIMESTAMP = type(0x03010700);
  static final Auid OPAQUE = type(0x04100400);

  // The dictionary's own list types. Files need not describe these, so the reader names them.
  private static final Auid AUID_LIST = type(0x7f000001);
  private static final Auid STRING_LIST = type(0x7f000002);
  private static final Auid INT64_LIST = type(0x7f000003);
  private static final Auid REFERENCE = type(0x7f000004);
  private static final Auid CLASS_POINTER = type(0x7f000005);
  private static final Auid TYPE_POINTER = type(0x7f000006);
  private static final Auid TYPE_POINTERS = type(0x7f000007);
  private static final Auid CLASS_SET = type(0x7f000008);
  private static final Auid TYPE_SET = type(0x7f000009);
  private static final Auid PROPERTY_SET = type(0x7f00000a);
  private static final Auid CLASS_OWNER = type(0x7f00000b);
  private static final Auid TYPE_OWNER = type(0x7f00000c);
  private static final Auid PROPERTY_OWNER = type(0x7f00000d);

  static final List<TypeDef> TYPES =
      List.of(
          new TypeDef.IntegerType(UINT8, "UInt8", 1, false),
          new TypeDef.IntegerType(UINT16, "UInt16", 2, false),
          new TypeDef.IntegerType(UINT32, "UInt32", 4, false),
          new TypeDef.IntegerType(INT64, "Int64", 8, true),
          new TypeDef.StructuralType(AUID, "AUID"),
          new TypeDef.EnumType(
              BOOLEAN, "Boolean", UINT8, List.of("False", "True"), List.of(0L, 1L)),
          new TypeDef.CharacterType(CHARACTER, "Character"),
          new TypeDef.StringType(STRING, "String", CHARACTER),
          new TypeDef.ListType(AUID_LIST, "AUIDArray", AUID),
          new TypeDef.ListType(STRING_LIST, "StringArray", STRING),
          new TypeDef.ListType(INT64_LIST, "Int64Array", INT64),
          new TypeDef.StructuralType(REFERENCE, "Reference"),
          new TypeDef.ReferenceType(CLASS_POINTER, "ClassPointer", metaClass(0x0201), false),
          new TypeDef.ReferenceType(TYPE_POINTER, "TypePointer", metaClass(0x0203), false),
          new TypeDef.ListType(TYPE_POINTERS, "TypePointerArray", TYPE_POINTER),
          new TypeDef.ReferenceType(CLASS_OWNER, "ClassOwner", metaClass(0x0201), true),
          new TypeDef.ReferenceType(TYPE_OWNER, "TypeOwner", metaClass(0x0203), true),
          new TypeDef.ReferenceType(PROPERTY_OWNER, "PropertyOwner", metaClass(0x0202), true),
          new TypeDef.SetType(CLASS_SET, "ClassSet", CLASS_OWNER),
          new TypeDef.SetType(TYPE_SET, "TypeSet", TYPE_OWNER),
          new TypeDef.SetType(PROPERTY_SET, "PropertySet", PROPERTY_OWNER));

  /** The classes that the dictionary itself is made of. */
  static final List<ClassDef> CLASSES = classes();

  private BuiltIns() {}

  private static Auid type(int code) {
    return Auid.parse("%08x-0000-0000-060e-2b3401040101".formatted(code));
  }

  static Auid metaClass(int code) {
    return Auid.parse("0d010101-%04x-0000-060e-2b3402060101".formatted(code));
  }

  private static List<ClassDef> classes() {
    Map<String, ClassDef> made = new HashMap<>();
    List<ClassDef> all = new ArrayList<>();
    class Maker {
      void add(Auid id, String name, String parent, PropertyDef... properties) {
        ClassDef def = new ClassDef(id, name, made.get(parent), List.of(properties));
        made.put(name, def);
        all.add(def);
      }
    }

    Maker m = new Maker();
    m.add(
        Auid.parse("b3b398a5-1c90-11d4-8053-080036210804"),
        "Root",
        null,
        of(META_DICTIONARY, "MetaDictionary", REFERENCE),
        of(HEADER, "Header", REFERENCE));
    m.add(
        metaClass(0x0225),
        "MetaDictionary",
        null,
        of(CLASS_DEFINITIONS, "ClassDefinitions", CLASS_SET),
        of(TYPE_DEFINITIONS, "TypeDefinitions", TYPE_SET));
    m.add(
        metaClass(0x0224),
        "MetaDefinition",
        null,
        of(0x0005, "Identification", AUID),
        of(NAME, "Name", STRING),
        of(0x0007, "Description", STRING));
    m.add(
        metaClass(0x0201),
        "ClassDefinition",
        "MetaDefinition",
        of(PARENT_CLASS, "ParentClass", CLASS_POINTER),
        of(PROPERTIES, "Properties", PROPERTY_SET),
        of(0x000a, "IsConcrete", BOOLEAN));
    m.add(
        metaClass(0x0202),
        "PropertyDefinition",
        "MetaDefinition",
        of(PROPERTY_TYPE, "Type", AUID),
        of(IS_OPTIONAL, "IsOptional", BOOLEAN),
        of(LOCAL_IDENTIFICATION, "LocalIdentification", UINT16),
        of(0x000e, "IsUniqueIdentifier", BOOLEAN));
    m.add(metaClass(0x0203), "TypeDefinition", "MetaDefinition");
    m.add(
        metaClass(0x0204),
        "TypeDefinitionInteger",
        "TypeDefinition",
        of(INTEGER_SIZE, "Size", UINT8),
        of(INTEGER_SIGNED, "IsSigned", BOOLEAN));
    m.add(
        metaClass(0x0205),
        "TypeDefinitionStrongObjectReference",
        "TypeDefinition",
        of(STRONG_REFERENCE_CLASS, "ReferencedType", CLASS_POINTER));
    m.add(
        metaClass(0x0206),
        "TypeDefinitionWeakObjectReference",
        "TypeDefinition",
        of(WEAK_REFERENCE_CLASS, "ReferencedType", CLASS_POINTER),
        of(0x0013, "TargetSet", AUID_LIST));
    m.add(
        metaClass(0x0207),
        "TypeDefinitionEnumeration",
        "TypeDefinition",
        of(ENUM_TYPE, "ElementType", TYPE_POINTER),
        of(ENUM_NAMES, "ElementNames", STRING_LIST),
        of(ENUM_VALUES, "ElementValues", INT64_LIST));
    m.add(
        metaClass(0x0208),
        "TypeDefinitionFixedArray",
        "TypeDefinition",
        of(FIXED_ARRAY_TYPE, "ElementType", TYPE_POINTER),
        of(FIXED_ARRAY_COUNT, "ElementCount", UINT32));
    m.add(
        metaClass(0x0209),
        "TypeDefinitionVariableArray",
        "TypeDefinition",
        of(VARIABLE_ARRAY_TYPE, "ElementType", TYPE_POINTER));
    m.add(
        metaClass(0x020a),
        "TypeDefinitionSet",
        "TypeDefinition",
        of(SET_TYPE, "ElementType", TYPE_POINTER));
    m.add(
        metaClass(0x020b),
        "TypeDefinitionString",
        "TypeDefinition",
        of(STRING_TYPE, "ElementType", TYPE_POINTER));
    m.add(metaClass(0x020c), "TypeDefinitionStream", "TypeDefinition");
    m.add(
        metaClass(0x020d),
        "TypeDefinitionRecord",
        "TypeDefinition",
        of(RECORD_TYPES, "MemberTypes", TYPE_POINTERS),
        of(RECORD_NAMES, "MemberNames", STRING_LIST));
    m.add(
        metaClass(0x020e),
        "TypeDefinitionRename",
        "TypeDefinition",
        of(RENAMED_TYPE, "RenamedType", TYPE_POINTER));
    m.add(
        metaClass(0x0220),
        "TypeDefinitionExtendibleEnumeration",
        "TypeDefinition",
        of(EXTENDIBLE_NAMES, "ElementNames", STRING_LIST),
        of(EXTENDIBLE_VALUES, "ElementValues", AUID_LIST));
    m.add(metaClass(0x0221), "TypeDefinitionIndirect", "TypeDefinition");
    m.add(metaClass(0x0222), "TypeDefinitionOpaque", "TypeDefinitionIndirect");
    m.add(metaClass(0x0223), "TypeDefinitionCharacter", "TypeDefinition");
    return List.copyOf(all);
  }

  private static PropertyDef of(int pid, String name, Auid type) {
    return new PropertyDef(pid, name, type, false);
  }
}
