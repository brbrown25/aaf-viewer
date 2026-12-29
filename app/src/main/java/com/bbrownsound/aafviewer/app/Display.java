package com.bbrownsound.aafviewer.app;

import com.bbrownsound.aafviewer.core.AafObject;
import com.bbrownsound.aafviewer.core.AafValue;
import com.bbrownsound.aafviewer.core.timeline.MobInfo;
import java.util.stream.Collectors;

/** Short texts for objects and values. */
final class Display {

  private static final int MAX_ITEMS = 24;
  private static final int MAX_LENGTH = 400;

  private Display() {}

  /** A value on one line. Long lists are cut, because some hold thousands of numbers. */
  static String value(AafValue value) {
    String text =
        value instanceof AafValue.ListValue list && list.items().size() > MAX_ITEMS
            ? list.items().stream()
                .limit(MAX_ITEMS)
                .map(AafValue::toString)
                .collect(
                    Collectors.joining(
                        ", ", "[", ", … (%,d values)]".formatted(list.items().size())))
            : value.toString();
    text = text.replaceAll("\\R", " ");
    return text.length() > MAX_LENGTH ? text.substring(0, MAX_LENGTH) + "…" : text;
  }

  /** A mob as it appears in a list: its name, and its file when that says more. */
  static String mob(AafObject mob) {
    String name = MobInfo.name(mob);
    return MobInfo.fileName(mob)
        .filter(file -> !file.equals(name))
        .map(file -> name + " – " + file)
        .orElse(name);
  }
}
