package com.bbrownsound.aafviewer.core.report;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** Writes a list as comma-separated values that spreadsheet programs open correctly. */
public final class Csv {

  /** Tells Excel that the text is UTF-8. Without it, names in many scripts come out wrong. */
  private static final String BYTE_ORDER_MARK = "\uFEFF";

  /** What makes a spreadsheet run a cell. The wide forms do so in some East Asian versions. */
  private static final Pattern FORMULA = Pattern.compile("[=+\\-@\\t\\r\\n＝＋－＠].*", Pattern.DOTALL);

  /** A number or timecode below zero, which cannot do anything. */
  private static final Pattern NEGATIVE = Pattern.compile("-[0-9][0-9:;.]*");

  /** A semicolon and a tab separate cells in some countries and programs. */
  private static final Pattern NEEDS_QUOTES = Pattern.compile("[\",;\\t\\r\\n]");

  private Csv() {}

  public static byte[] bytes(ListTable table) {
    String text =
        line(table.columns()) + table.rows().stream().map(Csv::line).collect(Collectors.joining());
    return (BYTE_ORDER_MARK + text).getBytes(StandardCharsets.UTF_8);
  }

  private static String line(List<String> cells) {
    return cells.stream().map(Csv::cell).collect(Collectors.joining(",", "", "\r\n"));
  }

  /**
   * One cell. Names come from the file, so text that would run as a formula gets an apostrophe in
   * front, which makes it plain text.
   */
  static String cell(String text) {
    boolean runs = FORMULA.matcher(text).matches() && !NEGATIVE.matcher(text).matches();
    String safe = runs ? "'" + text : text;
    return NEEDS_QUOTES.matcher(safe).find() ? '"' + safe.replace("\"", "\"\"") + '"' : safe;
  }
}
