package com.bbrownsound.aafviewer.app;

import com.bbrownsound.aafviewer.core.AafObject;
import com.bbrownsound.aafviewer.core.ClassDef;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.Properties;

/** Says in a sentence or two what each class of object is for. */
final class Explanations {

  private static final Properties TEXTS = load();

  private Explanations() {}

  /** The text for the object's class, or for the nearest class it extends that has one. */
  static String of(AafObject object) {
    return of(object.classDef().orElse(null));
  }

  static String of(ClassDef type) {
    for (ClassDef c = type; c != null; c = c.parent()) {
      String text = TEXTS.getProperty(c.name());
      if (text != null) {
        return text;
      }
    }
    return "";
  }

  private static Properties load() {
    Properties texts = new Properties();
    try (InputStream in = Explanations.class.getResourceAsStream("explanations.properties");
        Reader reader = new InputStreamReader(Objects.requireNonNull(in), StandardCharsets.UTF_8)) {
      texts.load(reader);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
    return texts;
  }
}
