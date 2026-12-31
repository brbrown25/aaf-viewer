package com.bbrownsound.aafviewer.app;

import java.io.IOException;

/** Says what is wrong in a lesson file, for the person who wrote it. */
final class LessonFormatException extends IOException {

  private static final long serialVersionUID = 1L;

  LessonFormatException(String message) {
    super(message);
  }
}
