package com.bbrownsound.aafviewer.core.timeline;

import com.bbrownsound.aafviewer.core.AafObject;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Optional;

/** Says in plain words what a mob is. */
public final class MobInfo {

  static final String NO_NAME = "(no name)";

  private MobInfo() {}

  /** What part the mob plays, such as "Master clip" or "Tape". */
  public static String role(AafObject mob) {
    if (mob.isA("MasterMob")) {
      return "Master clip";
    }
    if (mob.isA("CompositionMob")) {
      return "Sequence";
    }
    AafObject descriptor = Values.firstChild(mob, "EssenceDescription");
    if (descriptor == null) {
      return "Source";
    }
    if (descriptor.isA("TapeDescriptor")) {
      return "Tape";
    }
    if (descriptor.isA("FilmDescriptor")) {
      return "Film";
    }
    if (descriptor.isA("ImportDescriptor")) {
      return "Imported from";
    }
    return descriptor.isA("FileDescriptor") ? "Media file" : "Source";
  }

  /** The mob's name or, failing that, the name of its file. */
  public static String name(AafObject mob) {
    return mob.text("Name").filter(n -> !n.isBlank()).or(() -> fileName(mob)).orElse(NO_NAME);
  }

  /** The name of the file the mob describes, or empty when it does not say where a file is. */
  public static Optional<String> fileName(AafObject mob) {
    return mob.children("EssenceDescription").stream()
        .flatMap(d -> d.children("Locator").stream())
        .flatMap(l -> l.text("URLString").or(() -> l.text("Name")).stream())
        .filter(url -> !url.isBlank())
        .map(MobInfo::lastPart)
        .findFirst();
  }

  /** The name of the effect that an OperationGroup applies. */
  public static String effectName(AafObject operationGroup) {
    return Values.effectName(operationGroup);
  }

  private static String lastPart(String url) {
    String path = url;
    try {
      path = URLDecoder.decode(url.replace("+", "%2B"), StandardCharsets.UTF_8);
    } catch (IllegalArgumentException e) {
      // A stray percent sign: the text is not a proper URL, so show it as it is.
    }
    String trimmed = path.replaceAll("[/\\\\]+$", "");
    int slash = Math.max(trimmed.lastIndexOf('/'), trimmed.lastIndexOf('\\'));
    return trimmed.substring(slash + 1);
  }
}
