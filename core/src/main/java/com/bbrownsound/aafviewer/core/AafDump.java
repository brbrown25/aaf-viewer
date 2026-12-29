package com.bbrownsound.aafviewer.core;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

/** Prints a file's object tree as text. */
public final class AafDump {

  private final PrintStream out;

  AafDump(PrintStream out) {
    this.out = out;
  }

  /** Prints each file named on the command line. */
  public static void main(String[] args) {
    PrintStream out = new PrintStream(System.out, true, StandardCharsets.UTF_8);
    if (args.length == 0) {
      System.err.println("Name at least one AAF file.");
      System.exit(2);
    }
    for (String arg : args) {
      try (AafFile file = AafFile.open(Path.of(arg))) {
        new AafDump(out).print(file);
      } catch (IOException e) {
        System.err.println(e.getMessage());
        System.exit(1);
      }
    }
  }

  void print(AafFile file) {
    out.println(file.path().getFileName());
    print(file.header(), 1);
    file.problems().forEach(p -> out.println("Problem: " + p));
  }

  private void print(AafObject object, int depth) {
    String indent = "  ".repeat(depth);
    out.println(indent + object.className());
    for (AafProperty property : object.properties()) {
      if (property.form().isStrong()) {
        out.println(indent + "  " + property.name() + ":");
        property.children().forEach(child -> print(child, depth + 2));
      } else {
        out.println(indent + "  " + property);
      }
    }
  }
}
