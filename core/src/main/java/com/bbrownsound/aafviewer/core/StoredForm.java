package com.bbrownsound.aafviewer.core;

/** How a property is laid out on disk. */
public enum StoredForm {
  DATA(0x82),
  DATA_STREAM(0x42),
  STRONG_REFERENCE(0x22),
  STRONG_REFERENCE_VECTOR(0x32),
  STRONG_REFERENCE_SET(0x3a),
  WEAK_REFERENCE(0x02),
  WEAK_REFERENCE_VECTOR(0x12),
  WEAK_REFERENCE_SET(0x1a),
  /** A code this reader does not know. The bytes are kept as they are. */
  UNKNOWN(-1);

  private final int code;

  StoredForm(int code) {
    this.code = code;
  }

  static StoredForm of(int code) {
    for (StoredForm form : values()) {
      if (form.code == code) {
        return form;
      }
    }
    return UNKNOWN;
  }

  /** Whether the property owns the objects it refers to. */
  public boolean isStrong() {
    return this == STRONG_REFERENCE
        || this == STRONG_REFERENCE_VECTOR
        || this == STRONG_REFERENCE_SET;
  }

  /** Whether the property points at objects that something else owns. */
  public boolean isWeak() {
    return this == WEAK_REFERENCE || this == WEAK_REFERENCE_VECTOR || this == WEAK_REFERENCE_SET;
  }
}
