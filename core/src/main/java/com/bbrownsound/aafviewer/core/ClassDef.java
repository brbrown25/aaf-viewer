package com.bbrownsound.aafviewer.core;

import java.util.List;

/**
 * A class from the file's dictionary.
 *
 * @param parent the class it extends, or null for a root class
 * @param properties the properties it adds to those of its parent
 */
public record ClassDef(Auid id, String name, ClassDef parent, List<PropertyDef> properties) {

  /** Whether this class, or one it extends, has the given name. */
  public boolean isA(String className) {
    for (ClassDef c = this; c != null; c = c.parent) {
      if (c.name.equals(className)) {
        return true;
      }
    }
    return false;
  }
}
