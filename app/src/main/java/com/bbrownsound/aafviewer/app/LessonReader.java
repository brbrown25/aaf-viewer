package com.bbrownsound.aafviewer.app;

import com.bbrownsound.aafviewer.app.Lesson.Condition;
import com.bbrownsound.aafviewer.app.Lesson.Kind;
import com.bbrownsound.aafviewer.app.Lesson.Step;
import java.io.IOException;
import java.io.StringReader;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Reads a lesson from a text file with a name and a value on each line. The page for teachers in
 * the documentation describes the format. Nothing in a lesson is ever run.
 */
final class LessonReader {

  /** The tabs that a step can ask for, as the window calls them. */
  static final List<String> TABS =
      List.of("Timeline", "Connections", "Metadata", "Class model", "Check");

  private static final long MOST_BYTES = 1_000_000;
  private static final int MOST_STEPS = 200;
  private static final Set<String> HEAD = Set.of("title", "goal", "file");
  private static final Pattern STEP =
      Pattern.compile("step\\.([1-9][0-9]{0,3})(?:\\.(hint|done|then|choices))?");

  private final String text;
  private final Properties values = new Properties();

  private LessonReader(String text) {
    this.text = text;
  }

  static Lesson read(Path path) throws IOException {
    if (Files.size(path) > MOST_BYTES) {
      throw new LessonFormatException("This file is too large to be a lesson.");
    }
    return read(Files.readAllBytes(path));
  }

  static Lesson read(byte[] content) throws IOException {
    try {
      return parse(StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(content)).toString());
    } catch (CharacterCodingException e) {
      throw new LessonFormatException(
          "This is not a text file in UTF-8. Save the lesson again with UTF-8 as its encoding.");
    }
  }

  static Lesson parse(String text) throws LessonFormatException {
    // Some editors on Windows put an invisible mark at the start.
    return new LessonReader(text.startsWith("\uFEFF") ? text.substring(1) : text).lesson();
  }

  private Lesson lesson() throws LessonFormatException {
    try {
      values.load(new StringReader(text));
    } catch (IOException | IllegalArgumentException e) {
      throw new LessonFormatException(
          "A \\u in the text is not followed by four digits. Write \\\\ for a backslash.");
    }
    int count = checkKeys();
    String file = value("file");
    if (!file.isEmpty() && !file.equals("sample")) {
      throw wrong("file", "The only value is \"sample\". Leave the line out for other files.");
    }
    String title = required("title");
    String goal = required("goal");
    List<Step> steps = new ArrayList<>();
    for (int i = 1; i <= count; i++) {
      steps.add(step("step." + i));
    }
    return new Lesson(title, goal, !file.isEmpty(), List.copyOf(steps));
  }

  /** Finds names that are misspelled, repeated or out of order, and returns the last step. */
  private int checkKeys() throws LessonFormatException {
    Set<Integer> numbers = new TreeSet<>();
    for (String key : new TreeSet<>(values.stringPropertyNames())) {
      if (lines(key).size() > 1) {
        throw new LessonFormatException(
            "Line %d: There is already a \"%s\" on line %d."
                .formatted(lines(key).get(1), key, lines(key).getFirst()));
      }
      Matcher step = STEP.matcher(key);
      if (step.matches()) {
        numbers.add(Integer.valueOf(step.group(1)));
      } else if (!HEAD.contains(key)) {
        throw wrong(
            key,
            "This name is not known. Use title, goal, file, or step.1 with .hint, .done, .then or"
                + " .choices after it.");
      }
    }
    if (numbers.isEmpty()) {
      throw new LessonFormatException("The lesson has no steps. The first one is called step.1.");
    }
    int expected = 1;
    for (int number : numbers) {
      if (number != expected) {
        throw new LessonFormatException(
            "There is a step.%d but no step.%d.".formatted(number, expected));
      }
      expected++;
    }
    if (numbers.size() > MOST_STEPS) {
      throw new LessonFormatException("A lesson can have at most " + MOST_STEPS + " steps.");
    }
    return numbers.size();
  }

  private Step step(String key) throws LessonFormatException {
    String instruction = required(key);
    List<String> choices = choices(key + ".choices");
    Condition done = condition(key + ".done");
    boolean question = done != null && done.kind() == Kind.ANSWER;
    if (question && !choices.contains(done.what())) {
      throw wrong(
          key + ".done",
          choices.isEmpty()
              ? "An answer needs a line with " + key + ".choices."
              : "\"" + done.what() + "\" is not one of the choices.");
    }
    if (!question && !choices.isEmpty()) {
      throw wrong(key + ".choices", "Say which is right with " + key + ".done=answer: …");
    }
    return new Step(instruction, value(key + ".hint"), done, value(key + ".then"), choices);
  }

  private List<String> choices(String key) throws LessonFormatException {
    String value = value(key);
    if (value.isEmpty()) {
      return List.of();
    }
    List<String> choices = Arrays.stream(value.split("\\|", -1)).map(String::strip).toList();
    if (choices.size() < 2
        || choices.contains("")
        || choices.stream().distinct().count() < choices.size()) {
      throw wrong(key, "Write two or more different answers with | between them.");
    }
    return choices;
  }

  private Condition condition(String key) throws LessonFormatException {
    String value = value(key);
    if (value.isEmpty()) {
      return null;
    }
    int colon = value.indexOf(':');
    String word = (colon < 0 ? value : value.substring(0, colon)).strip();
    Kind kind =
        Stream.of(Kind.values())
            .filter(k -> k.name().equalsIgnoreCase(word))
            .findFirst()
            .orElseThrow(() ->
                wrong(
                    key,
                    "\"%s\" is not known. Start with tab:, select:, open:, finding: or answer:."
                        .formatted(word)));
    String what = colon < 0 ? "" : value.substring(colon + 1).strip();
    String name = "";
    if (kind == Kind.SELECT && what.contains(",")) {
      name = what.substring(what.indexOf(',') + 1).strip();
      what = what.substring(0, what.indexOf(',')).strip();
    }
    if (what.isEmpty()) {
      throw wrong(key, "Something has to follow \"" + word.toLowerCase(Locale.ROOT) + ":\".");
    }
    if (kind == Kind.TAB && TABS.stream().noneMatch(what::equalsIgnoreCase)) {
      throw wrong(key, "There is no such tab. Use one of: " + String.join(", ", TABS) + ".");
    }
    return new Condition(kind, what, name);
  }

  private String value(String key) {
    return values.getProperty(key, "").strip();
  }

  private String required(String key) throws LessonFormatException {
    String value = value(key);
    if (value.isEmpty()) {
      throw values.containsKey(key)
          ? wrong(key, "There is no text after it.")
          : new LessonFormatException("The line \"" + key + "=\" is missing.");
    }
    return value;
  }

  private LessonFormatException wrong(String key, String problem) {
    List<Integer> lines = lines(key);
    String place = lines.isEmpty() ? "" : "Line " + lines.getFirst() + ", ";
    return new LessonFormatException(place + key + ": " + problem);
  }

  /** The numbers of the lines that give a name its value. */
  private List<Integer> lines(String key) {
    Pattern start = Pattern.compile("\\s*" + Pattern.quote(key) + "\\s*(?:[=:].*|\\s.*|$)");
    List<Integer> found = new ArrayList<>();
    boolean continued = false;
    int number = 0;
    for (String line : text.lines().toList()) {
      number++;
      if (!continued && start.matcher(line).matches()) {
        found.add(number);
      }
      boolean comment = !continued && line.strip().matches("[#!].*");
      int slashes = line.length() - line.replaceAll("\\\\+$", "").length();
      continued = !comment && slashes % 2 != 0;
    }
    return found;
  }
}
