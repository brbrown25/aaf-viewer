package com.bbrownsound.aafviewer.core.graph;

import java.util.List;
import java.util.stream.Stream;

/**
 * Boxes and the lines between them.
 *
 * @param cut whether some boxes were left out because there were too many
 */
public record Graph(List<Node> nodes, List<Edge> edges, boolean cut) {

  /** What a box stands for. */
  public enum Kind {
    SEQUENCE,
    CLIP,
    SOURCE,
    /** A mob that something refers to and that is not in the file. */
    MISSING,
    OBJECT,
    DEFINITION,
    CLASS,
    /** A class that the file describes and has no objects of. */
    UNUSED_CLASS
  }

  /** What a line means. */
  public enum Link {
    /** From an object to the material it uses. */
    SOURCE,
    /** From an object, or class, to what it owns: a strong reference. */
    OWNS,
    /** From an object, or class, to what it only points at: a weak reference. */
    REFERS,
    /** From a class to one that extends it. */
    EXTENDED_BY
  }

  /**
   * A box.
   *
   * @param key what it stands for: an object, or the identifier of a class or of a missing mob
   * @param children the boxes inside it
   * @param expandable whether there is more to show
   * @param expanded whether that is shown now
   */
  public record Node(
      Object key,
      Kind kind,
      String title,
      String subtitle,
      List<String> lines,
      List<Node> children,
      boolean expandable,
      boolean expanded) {}

  /**
   * A line from one box to another.
   *
   * @param count how many references it stands for
   */
  public record Edge(Object from, Object to, Link link, String label, int count) {}

  /** Every box, including those inside others. */
  public Stream<Node> allNodes() {
    return nodes.stream().flatMap(n -> Stream.concat(Stream.of(n), n.children().stream()));
  }
}
