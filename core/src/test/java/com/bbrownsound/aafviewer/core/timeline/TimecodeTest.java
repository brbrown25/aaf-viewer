package com.bbrownsound.aafviewer.core.timeline;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class TimecodeTest {

  @ParameterizedTest
  @CsvSource({
    "1474263, 25, false, 16:22:50:13",
    "0, 24, false, 00:00:00:00",
    "-1, 25, false, -00:00:00:01",
    "2160000, 25, false, 00:00:00:00",
    // Drop-frame skips ;00 and ;01 at each minute that is not a multiple of ten.
    "1799, 30, true, 00:00:59;29",
    "1800, 30, true, 00:01:00;02",
    "3597, 30, true, 00:01:59;29",
    "3598, 30, true, 00:02:00;02",
    "17981, 30, true, 00:09:59;29",
    "17982, 30, true, 00:10:00;00",
    "107892, 30, true, 01:00:00;00",
    "3600, 60, true, 00:01:00;04",
    "215784, 60, true, 01:00:00;00"
  })
  void writesAddresses(long frame, int fps, boolean drop, String expected) {
    assertEquals(expected, new Timecode(frame, fps, drop).toString());
  }

  @ParameterizedTest
  @CsvSource({"25, 1, 25", "30000, 1001, 29.970", "48000, 1, 48000"})
  void editRatesConvertBothWays(int numerator, int denominator, String text) {
    EditRate rate = new EditRate(numerator, denominator);
    assertEquals(text, rate.toString());
    for (long unit : new long[] {0, 1, 2, 999, 1_000_003}) {
      assertEquals(unit, rate.units(rate.seconds(unit)));
    }
  }
}
