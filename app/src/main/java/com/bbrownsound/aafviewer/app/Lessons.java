package com.bbrownsound.aafviewer.app;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Objects;

/** The lessons that come with the app, in the order to take them. */
final class Lessons {

  private static final List<String> FILES =
      List.of("find-the-recording.txt", "the-edit-and-the-media.txt", "ready-to-send.txt");

  private Lessons() {}

  static List<Lesson> builtIn() {
    return FILES.stream().map(Lessons::load).toList();
  }

  private static Lesson load(String file) {
    try (InputStream in =
        Objects.requireNonNull(Lessons.class.getResourceAsStream("lessons/" + file), file)) {
      return LessonReader.read(in.readAllBytes());
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
