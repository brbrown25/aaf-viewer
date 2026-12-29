package com.bbrownsound.aafviewer.core;

import java.util.Collections;
import java.util.List;
import java.util.Optional;

/** One object in the file: a mob, a clip, a transition, a definition and so on. */
public final class AafObject {

  private final AafFile file;
  private final Auid classId;
  private final AafObject parent;
  private final String key;
  private List<AafProperty> properties = List.of();

  AafObject(AafFile file, Auid classId, AafObject parent, String key) {
    this.file = file;
    this.classId = classId;
    this.parent = parent;
    this.key = key;
  }

  void setProperties(List<AafProperty> properties) {
    this.properties = Collections.unmodifiableList(properties);
  }

  AafFile file() {
    return file;
  }

  /** The identifier that finds this object in the set that owns it, or null outside a set. */
  String key() {
    return key;
  }

  public Auid classId() {
    return classId;
  }

  /** The object that owns this one, or null for the root. */
  public AafObject parent() {
    return parent;
  }

  /** The object's class, or empty when the file's dictionary does not describe it. */
  public Optional<ClassDef> classDef() {
    return Optional.ofNullable(file.dictionary().classDef(classId));
  }

  /** The class name, or the class identifier when the class has no name in this file. */
  public String className() {
    return classDef().map(ClassDef::name).orElseGet(classId::toString);
  }

  /** Whether the object's class is, or extends, the named class. */
  public boolean isA(String name) {
    return classDef().map(c -> c.isA(name)).orElse(false);
  }

  /** The properties that are present, in the order they are stored. */
  public List<AafProperty> properties() {
    return properties;
  }

  public Optional<AafProperty> property(String name) {
    return properties.stream().filter(p -> p.name().equals(name)).findFirst();
  }

  AafProperty property(int pid) {
    for (AafProperty property : properties) {
      if (property.pid() == pid) {
        return property;
      }
    }
    return null;
  }

  public Optional<AafValue> value(String name) {
    return property(name).map(AafProperty::value);
  }

  /** The text of a property, or empty when it is absent or is not text. */
  public Optional<String> text(String name) {
    return value(name)
        .filter(AafValue.TextValue.class::isInstance)
        .map(v -> ((AafValue.TextValue) v).text());
  }

  /** The objects a property owns, or an empty list. */
  public List<AafObject> children(String name) {
    return property(name).map(AafProperty::children).orElse(List.of());
  }

  /** The class name, followed by the object's own name if it has one. */
  @Override
  public String toString() {
    return text("Name").map(n -> className() + " \"" + n + '"').orElseGet(this::className);
  }
}
