package com.bbrownsound.aafviewer.core;

import java.nio.ByteBuffer;
import java.util.HexFormat;

/**
 * The 32-byte identifier of a mob, a SMPTE UMID. Clips use it to say which mob they come from.
 *
 * @param label the 12-byte SMPTE label, in hex
 * @param length the length byte
 * @param instance the 3-byte instance number, high byte first
 * @param material the part that is unique to the material
 */
public record MobId(String label, int length, int instance, Auid material) {

  static final int SIZE = 32;

  static MobId read(ByteBuffer in) {
    byte[] label = new byte[12];
    in.get(label);
    int length = Byte.toUnsignedInt(in.get());
    int instance = 0;
    for (int i = 0; i < 3; i++) {
      instance = instance << 8 | Byte.toUnsignedInt(in.get());
    }
    return new MobId(HexFormat.of().formatHex(label), length, instance, Auid.read(in));
  }

  /** Whether every byte is zero, which marks the end of a chain of source clips. */
  public boolean isZero() {
    return length == 0
        && instance == 0
        && label.chars().allMatch(c -> c == '0')
        && material.uuid().getMostSignificantBits() == 0
        && material.uuid().getLeastSignificantBits() == 0;
  }

  /** The form the AAF SDK's own tools print. */
  @Override
  public String toString() {
    return "%s-%02x-%02x-%02x-%02x-%s"
        .formatted(
            label,
            length,
            instance >> 16,
            instance >> 8 & 0xff,
            instance & 0xff,
            material.toString().replace("-", ""));
  }
}
