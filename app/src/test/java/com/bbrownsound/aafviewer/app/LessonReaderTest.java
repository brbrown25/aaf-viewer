package com.bbrownsound.aafviewer.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bbrownsound.aafviewer.app.Lesson.Condition;
import com.bbrownsound.aafviewer.app.Lesson.Kind;
import com.bbrownsound.aafviewer.app.Lesson.Step;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LessonReaderTest {

  private static final String HEAD = "title=T\ngoal=G\n";

  /** The example in the documentation, as a teacher would copy it. */
  static String example() throws Exception {
    String page = Files.readString(Path.of(System.getProperty("aaf.teachers-page")));
    String start = "```properties\n";
    int from = page.replace("\r\n", "\n").indexOf(start) + start.length();
    String text = page.replace("\r\n", "\n").substring(from);
    return text.substring(0, text.indexOf("```"));
  }

  @Test
  void readsTheExampleInTheDocumentation() throws Exception {
    Lesson lesson = LessonReader.parse(example());
    assertEquals("Meet the sound tracks", lesson.title());
    assertTrue(lesson.usesSample());
    assertEquals(4, lesson.steps().size());
    assertEquals(new Condition(Kind.OPEN, "Audio Pan", ""), lesson.steps().get(0).done());
    assertEquals(
        new Condition(Kind.SELECT, "OperationGroup", "Audio Pan"), lesson.steps().get(1).done());
    assertEquals(3, lesson.steps().get(2).choices().size());
    assertNull(lesson.steps().get(3).done());
  }

  @Test
  void readsEveryPartOfAStep() throws Exception {
    Lesson lesson =
        LessonReader.parse(
            "\uFEFF# step.1=not this\n"
                + HEAD
                + "step.1=Où \\\n   est-il ?\nstep.1.hint=H\nstep.1.done=TAB: check\nstep.1.then=A\n");
    assertFalse(lesson.usesSample());
    assertEquals(
        List.of(new Step("Où est-il ?", "H", new Condition(Kind.TAB, "check", ""), "A", List.of())),
        lesson.steps());
  }

  @Test
  void theBuiltInLessonsCanBeRead() {
    List<Lesson> lessons = Lessons.builtIn();
    assertEquals(3, lessons.size());
    assertTrue(lessons.stream().allMatch(Lesson::usesSample));
  }

  @Test
  void saysWhatIsWrongAndWhere() {
    wrong("goal=G\nstep.1=S\n", "The line \"title=\" is missing.");
    wrong("title=\ngoal=G\nstep.1=S\n", "Line 1, title: There is no text after it.");
    wrong(HEAD, "The lesson has no steps. The first one is called step.1.");
    wrong(HEAD + "step.1=S\nstep.3=S\n", "There is a step.3 but no step.2.");
    wrong(HEAD + "step.1.hint=S\n", "The line \"step.1=\" is missing.");
    wrong(HEAD + "step.1=S\nstep.1=S\n", "Line 4: There is already a \"step.1\" on line 3.");
    wrong(HEAD + "file=mine.aaf\nstep.1=S\n", "Line 3, file: The only value is \"sample\".");
    wrong(HEAD + "step.1=S\n\nstep.1.tip=S\n", "Line 5, step.1.tip: This name is not known.");
    wrong(HEAD + "step.1=S\nstep.01=S\n", "Line 4, step.01: This name is not known.");
    wrong(HEAD + "step.1=C:\\users\n", "A \\u in the text is not followed by four digits.");
    StringBuilder many = new StringBuilder(HEAD);
    for (int i = 1; i <= 201; i++) {
      many.append("step.").append(i).append("=S\n");
    }
    wrong(many.toString(), "A lesson can have at most 200 steps.");
  }

  @Test
  void saysWhatIsWrongWithACondition() {
    String step = HEAD + "step.1=S\n";
    String at = "Line 4, step.1.done: ";
    wrong(step + "step.1.done=run: this\n", at + "\"run\" is not known.");
    wrong(step + "step.1.done=Check\n", at + "\"Check\" is not known.");
    wrong(step + "step.1.done=open:\n", at + "Something has to follow \"open:\".");
    wrong(step + "step.1.done=select: , A\n", at + "Something has to follow \"select:\".");
    wrong(step + "step.1.done=tab: Sound\n", at + "There is no such tab.");
    wrong(step + "step.1.done=answer: A\n", at + "An answer needs a line with step.1.choices.");
    wrong(
        step + "step.1.done=answer: C\nstep.1.choices=A | B\n",
        at + "\"C\" is not one of the choices.");
    at = "Line 4, step.1.choices: ";
    wrong(step + "step.1.choices=A | B\n", at + "Say which is right");
    for (String choices : List.of("A", "A | ", "A | A")) {
      wrong(
          step + "step.1.choices=" + choices + "\nstep.1.done=answer: A\n",
          at + "Write two or more different answers");
    }
  }

  /** What looks like a name inside a longer text is not one. */
  @Test
  void countsLinesAsTheFormatDoes() {
    wrong(
        HEAD + "step.1=S \\\nstep.1.done=open: \n# \\\nstep.1.done : tab\n",
        "Line 6, step.1.done: Something has to follow \"tab:\".");
  }

  @Test
  void refusesFilesThatAreNotLessons(@TempDir Path folder) throws Exception {
    Path file = folder.resolve("lesson.txt");
    Files.write(file, "title=Où".getBytes(StandardCharsets.UTF_16));
    assertTrue(message(file).startsWith("This is not a text file in UTF-8."));
    Files.write(file, new byte[1_000_001]);
    assertEquals("This file is too large to be a lesson.", message(file));
    Files.writeString(file, HEAD + "step.1=S");
    assertEquals("T", LessonReader.read(file).title());
  }

  private static String message(Path file) {
    return assertThrows(LessonFormatException.class, () -> LessonReader.read(file)).getMessage();
  }

  private static void wrong(String text, String message) {
    String actual =
        assertThrows(LessonFormatException.class, () -> LessonReader.parse(text)).getMessage();
    assertTrue(actual.startsWith(message), actual);
  }
}
