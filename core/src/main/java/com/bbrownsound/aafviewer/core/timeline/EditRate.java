package com.bbrownsound.aafviewer.core.timeline;

import com.bbrownsound.aafviewer.core.AafObject;
import com.bbrownsound.aafviewer.core.AafValue;

/**
 * How many edit units there are in a second: 25/1 for PAL video, 48000/1 for audio samples.
 *
 * @param numerator always positive
 * @param denominator always positive
 */
public record EditRate(int numerator, int denominator) {

  /** One unit a second, for tracks that do not say. */
  static final EditRate ONE = new EditRate(1, 1);

  /** The edit rate of a track, or one unit a second when it does not say. */
  public static EditRate of(AafObject slot) {
    return slot.value("EditRate").orElse(null) instanceof AafValue.RationalValue r
            && r.numerator() > 0
            && r.denominator() > 0
        ? new EditRate(r.numerator(), r.denominator())
        : ONE;
  }

  public double seconds(long units) {
    return (double) units * denominator / numerator;
  }

  /** The unit that contains a moment. */
  public long units(double seconds) {
    // The small addition stops 0.04 s at 25/1 from landing just below unit 1.
    return (long) Math.floor(seconds * numerator / denominator + 1e-6);
  }

  /** Converts a position in this rate to the same moment in another. */
  long convert(long units, EditRate to) {
    return equals(to) ? units : to.units(seconds(units));
  }

  @Override
  public String toString() {
    return denominator == 1
        ? Integer.toString(numerator)
        : "%.5g".formatted((double) numerator / denominator);
  }
}
