package com.bbrownsound.aafviewer.core;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.zip.GZIPInputStream;

/**
 * Puts objects into the text form that the AAF SDK's InfoDumper prints, so that this reader can be
 * compared with the reference implementation. An object becomes its class and its sorted
 * properties; objects it owns are left out, because they are compared in their own right.
 */
final class InfoDumperText {

  private static final Pattern OBJECT = Pattern.compile("( *)Object of Class: (.*)");
  private static final Pattern PROPERTY = Pattern.compile("( *)([A-Za-z][A-Za-z0-9_ ]*): ?(.*)");
  private static final Pattern OWNED = Pattern.compile("Strong Object Reference .*");
  private static final Pattern STREAM = Pattern.compile("\\{/\\* size: (\\d+) bytes \\*/.*");
  private static final String[] MONTHS = {
    "Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"
  };

  private InfoDumperText() {}

  private static final class Open {
    final int indent;
    final String className;
    final TreeSet<String> properties = new TreeSet<>();

    Open(int indent, String className) {
      this.indent = indent;
      this.className = className;
    }

    @Override
    public String toString() {
      return className + properties;
    }
  }

  static boolean isAvailable(String sample) {
    return InfoDumperText.class.getResource("/infodumper/" + sample + ".txt.gz") != null;
  }

  /** The mobs and everything below them, as InfoDumper printed them. */
  static List<String> expected(String sample) throws IOException {
    List<Open> done = new ArrayList<>();
    Deque<Open> open = new ArrayDeque<>();
    try (InputStream in =
            InfoDumperText.class.getResourceAsStream("/infodumper/" + sample + ".txt.gz");
        BufferedReader lines =
            new BufferedReader(
                new InputStreamReader(new GZIPInputStream(in), StandardCharsets.ISO_8859_1))) {
      boolean inMobs = false;
      for (String line = lines.readLine(); line != null; line = lines.readLine()) {
        if (line.startsWith("Mobs: ")) {
          inMobs = true;
          continue;
        }
        if (line.startsWith("EssenceData: ")) {
          break;
        }
        Matcher object = OBJECT.matcher(line);
        Matcher property = PROPERTY.matcher(line);
        if (!inMobs) {
          continue;
        }
        if (object.matches()) {
          int indent = object.group(1).length();
          while (!open.isEmpty() && open.peek().indent >= indent) {
            open.pop();
          }
          Open next = new Open(indent, object.group(2).strip());
          open.push(next);
          done.add(next);
        } else if (property.matches()) {
          int indent = property.group(1).length();
          while (open.size() > 1 && open.peek().indent > indent) {
            open.pop();
          }
          String value = property.group(3).strip();
          if (!open.isEmpty()
              && open.peek().indent == indent
              && !value.isEmpty()
              && !OWNED.matcher(value).matches()) {
            Matcher stream = STREAM.matcher(value);
            open.peek()
                .properties
                .add(
                    property.group(2)
                        + ": "
                        + (stream.matches() ? stream.group(1) + " bytes" : squeeze(value)));
          }
        }
      }
    }
    return done.stream().map(Open::toString).sorted().toList();
  }

  /** The mobs and everything below them, as this reader sees them. */
  static List<String> actual(AafFile file) {
    return file.mobs().stream()
        .flatMap(mob -> Samples.tree(mob).stream())
        .map(InfoDumperText::describe)
        .sorted()
        .toList();
  }

  private static String describe(AafObject object) {
    TreeSet<String> properties = new TreeSet<>();
    for (AafProperty property : object.properties()) {
      String text = property.form().isStrong() ? "" : squeeze(property(property));
      if (!text.isEmpty()) {
        properties.add(property.name() + ": " + text);
      }
    }
    return object.className() + properties;
  }

  private static String property(AafProperty property) {
    AafFile file = property.owner().file();
    TypeDef type = property.definition().map(d -> file.dictionary().typeDef(d.type())).orElse(null);
    return switch (type) {
      case TypeDef.IndirectType _ -> "(indirect) " + format(property.value());
      case TypeDef.SetType _ when property.value() instanceof AafValue.ListValue(var items) ->
          "Set[%d]".formatted(items.size());
      case TypeDef.CharacterType _ when property.value() instanceof AafValue.TextValue(var c) ->
          "0x%x".formatted((int) c.charAt(0));
      case TypeDef.ListType _
          when property.value() instanceof AafValue.ListValue(var items)
              && !items.isEmpty()
              && items.getFirst() instanceof AafValue.TextValue ->
          characters(items);
      case null, default -> format(property.value());
    };
  }

  /** InfoDumper prints a list of strings as the characters it is stored as. */
  private static String characters(List<AafValue> strings) {
    StringBuilder text = new StringBuilder();
    int i = 0;
    for (AafValue string : strings) {
      for (char c : (((AafValue.TextValue) string).text() + '\0').toCharArray()) {
        text.append(" [%x]: 0x%x".formatted(i++, (int) c));
      }
    }
    return text.toString();
  }

  /** InfoDumper prints Latin-1 only, and a string's later lines are not part of its first. */
  private static String latin1(String text) {
    StringBuilder out = new StringBuilder("\"");
    for (int i = 0; i < text.length(); i++) {
      char c = text.charAt(i);
      if (c == '\n' || c == '\r') {
        return out.toString();
      }
      out.append(Character.isSurrogate(c) ? "\\u%x".formatted((int) c) : c > 255 ? "?" : c);
    }
    return out.append('"').toString();
  }

  private static String format(AafValue value) {
    return switch (value) {
      case AafValue.RationalValue v -> "{ " + v + " }";
      case AafValue.TextValue v -> latin1(v.text());
      case AafValue.AuidValue v -> format(v.id());
      case AafValue.ExtendibleEnumValue v -> v.name() == null ? format(v.id()) : v.name();
      case AafValue.OpaqueValue v -> "Opaque Key = " + format(v.key());
      case AafValue.MobIdValue v -> format(v.id());
      case AafValue.TimestampValue v ->
          "%s %d, %d %d:%02d:%02d.%02d GMT"
              .formatted(
                  v.month() == 0 ? "Month 0" : MONTHS[v.month() - 1],
                  v.day(),
                  v.year(),
                  v.hour(),
                  v.minute(),
                  v.second(),
                  v.hundredths());
      case AafValue.RecordValue v ->
          v.fields().values().stream()
              .map(InfoDumperText::format)
              .collect(Collectors.joining(", ", "{ ", " }"));
      case AafValue.ListValue v -> {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < v.items().size(); i++) {
          text.append(" [%x]: ".formatted(i)).append(format(v.items().get(i)));
        }
        yield text.toString();
      }
      case AafValue.References v ->
          v.targets().stream()
              .map(r -> r.target() == null ? r.key() : r.target().text("Name").orElse(r.key()))
              .collect(Collectors.joining(", "));
      case AafValue.StreamValue v -> v.size() + " bytes";
      default -> value.toString();
    };
  }

  private static String format(Auid id) {
    long high = id.uuid().getMostSignificantBits();
    long low = id.uuid().getLeastSignificantBits();
    StringBuilder bytes = new StringBuilder();
    for (int shift = 56; shift >= 0; shift -= 8) {
      bytes.append(bytes.isEmpty() ? "" : ", ").append("0x%x".formatted(low >>> shift & 0xff));
    }
    return "{ 0x%08x, 0x%04x, 0x%04x, { %s } }"
        .formatted(high >>> 32, high >>> 16 & 0xffff, high & 0xffff, bytes);
  }

  private static String format(MobId id) {
    StringBuilder label = new StringBuilder();
    for (int i = 0; i < id.label().length(); i += 2) {
      int b = Integer.parseInt(id.label().substring(i, i + 2), 16);
      label.append(label.isEmpty() ? "" : ",").append("0x%x".formatted(b));
    }
    return "{ {%s}0x%x, 0x%x, 0x%x, 0x%x, %s }"
        .formatted(
            label,
            id.length(),
            id.instance() >> 16,
            id.instance() >> 8 & 0xff,
            id.instance() & 0xff,
            format(id.material()));
  }

  /** Hides differences that carry no information: spacing, element numbers and type names. */
  private static String squeeze(String text) {
    return text.replaceAll("\\(indirect type: [^)]*\\)", "(indirect)")
        .replaceAll("Set\\[(\\d+)\\] of .*", "Set[$1]")
        .replaceAll("(\\b[A-Za-z]\\w* +)?\\[[0-9a-f]+\\]:", "[]:")
        .replaceAll("\\s+", " ")
        .strip();
  }
}
