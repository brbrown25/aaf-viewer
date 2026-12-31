package com.bbrownsound.aafviewer.core.report;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class CsvTest {

  @Test
  void quotesWhatWouldBreakACell() {
    assertEquals("plain name", Csv.cell("plain name"));
    assertEquals("\"a,b\"", Csv.cell("a,b"));
    assertEquals("\"a;=1\"", Csv.cell("a;=1"));
    assertEquals("\"the \"\"best\"\" take\"", Csv.cell("the \"best\" take"));
    assertEquals("\"two\r\nlines\"", Csv.cell("two\r\nlines"));
  }

  @ParameterizedTest
  @ValueSource(strings = {"=1+1", "+1", "@SUM(A1)", "-1+cmd|' /C calc'!A0", "-A1", "＝1+1"})
  void aFormulaBecomesText(String formula) {
    assertEquals("'" + formula, Csv.cell(formula));
  }

  @Test
  void aFormulaBehindATabOrInQuotesBecomesText() {
    assertEquals("\"'\t=1\"", Csv.cell("\t=1"));
    assertEquals("\"'=HYPERLINK(\"\"x\"\",1)\"", Csv.cell("=HYPERLINK(\"x\",1)"));
  }

  @ParameterizedTest
  @ValueSource(strings = {"-12", "-1.5", "-00:00:01:00", "-00:00:01;02", "take-2", "1=1"})
  void numbersAndNamesKeepTheirValue(String text) {
    assertEquals(text.contains(";") ? '"' + text + '"' : text, Csv.cell(text));
  }

  @Test
  void otherScriptsAreMarkedAsUtf8() {
    byte[] bytes =
        Csv.bytes(
            new ListTable("Clips", List.of("Name", "Track"), List.of(List.of("夜の海 é", "A1"))));
    assertArrayEquals(new byte[] {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF}, Arrays.copyOf(bytes, 3));
    assertEquals(
        "Name,Track\r\n夜の海 é,A1\r\n",
        new String(bytes, 3, bytes.length - 3, StandardCharsets.UTF_8));
  }
}
