package com.bbrownsound.aafviewer.core.graph;

import com.bbrownsound.aafviewer.core.AafFile;
import com.bbrownsound.aafviewer.core.AafObject;
import com.bbrownsound.aafviewer.core.Auid;
import com.bbrownsound.aafviewer.core.ClassDef;
import com.bbrownsound.aafviewer.core.MetaDictionary;
import com.bbrownsound.aafviewer.core.PropertyDef;
import com.bbrownsound.aafviewer.core.TypeDef;
import com.bbrownsound.aafviewer.core.graph.Graph.Edge;
import com.bbrownsound.aafviewer.core.graph.Graph.Kind;
import com.bbrownsound.aafviewer.core.graph.Graph.Link;
import com.bbrownsound.aafviewer.core.graph.Graph.Node;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

/** The classes that a file describes in its dictionary: what extends what, and what holds what. */
public final class ClassModel {

  /** Which classes to show. */
  public enum Scope {
    /** Those the file has objects of, and the classes they extend. */
    USED,
    /** Every class the file describes. */
    ALL,
    /** One class, the ones it extends, the ones that extend it, and those it is linked to. */
    AROUND
  }

  private static final int MAX_LINES = 8;

  private final MetaDictionary dictionary;
  private final Set<Auid> used = new HashSet<>();

  public ClassModel(AafFile file) {
    dictionary = file.dictionary();
    collect(file.header());
  }

  private void collect(AafObject object) {
    object.classDef().ifPresent(c -> withParents(c).forEach(p -> used.add(p.id())));
    object.properties().forEach(p -> p.children().forEach(this::collect));
  }

  private static List<ClassDef> withParents(ClassDef type) {
    List<ClassDef> all = new ArrayList<>();
    for (ClassDef c = type; c != null; c = c.parent()) {
      all.add(c);
    }
    return all;
  }

  /**
   * Makes the diagram.
   *
   * @param focus the class in the middle, for {@link Scope#AROUND}
   * @param properties whether to list the properties of each class
   * @param references whether to draw lines for what classes own and point at
   */
  public Graph of(Scope scope, ClassDef focus, boolean properties, boolean references) {
    Collection<ClassDef> all = dictionary.classes();
    Stream<ClassDef> wanted =
        switch (scope) {
          case USED -> all.stream().filter(c -> used.contains(c.id()));
          case ALL -> all.stream().filter(c -> !c.name().equals("Root"));
          case AROUND -> focus == null ? Stream.empty() : around(focus).stream();
        };
    List<ClassDef> classes = wanted.sorted(Comparator.comparing(ClassDef::name)).toList();
    List<ClassDef> line = specific(focus);
    Set<Auid> shown = new HashSet<>();
    classes.forEach(c -> shown.add(c.id()));
    List<Node> nodes = new ArrayList<>();
    List<Edge> edges = new ArrayList<>();
    for (ClassDef c : classes) {
      nodes.add(node(c, lines(scope, c, focus, properties)));
      if (c.parent() != null && shown.contains(c.parent().id())) {
        edges.add(new Edge(c.parent().id(), c.id(), Link.EXTENDED_BY, "", 1));
      }
      for (PropertyDef property : references ? c.properties() : List.<PropertyDef>of()) {
        MetaDictionary.Reference reference = dictionary.reference(property);
        if (reference != null
            && shown.contains(reference.target().id())
            && (scope != Scope.AROUND || concerns(line, c, reference.target()))) {
          Link link = reference.strong() ? Link.OWNS : Link.REFERS;
          edges.add(new Edge(c.id(), reference.target().id(), link, property.name(), 1));
        }
      }
    }
    return new Graph(List.copyOf(nodes), List.copyOf(edges), false);
  }

  /**
   * How many properties to list: all of them for the class in the middle, none for those near it.
   */
  private static int lines(Scope scope, ClassDef type, ClassDef focus, boolean properties) {
    if (scope == Scope.AROUND) {
      return type.equals(focus) ? Integer.MAX_VALUE : 0;
    }
    return properties ? MAX_LINES : 0;
  }

  private static boolean concerns(List<ClassDef> line, ClassDef from, ClassDef to) {
    return line.contains(from) || line.contains(to);
  }

  /** A class and those it extends, without the one that everything extends. */
  private static List<ClassDef> specific(ClassDef type) {
    return withParents(type).stream().filter(c -> c.equals(type) || c.parent() != null).toList();
  }

  private Collection<ClassDef> around(ClassDef focus) {
    Set<ClassDef> near = new LinkedHashSet<>(withParents(focus));
    List<ClassDef> line = specific(focus);
    for (ClassDef own : line) {
      for (PropertyDef property : own.properties()) {
        MetaDictionary.Reference reference = dictionary.reference(property);
        if (reference != null) {
          near.add(reference.target());
        }
      }
    }
    for (ClassDef other : dictionary.classes()) {
      boolean holds =
          other.properties().stream()
              .map(dictionary::reference)
              .anyMatch(r -> r != null && line.contains(r.target()));
      if (holds || focus.equals(other.parent())) {
        near.add(other);
      }
    }
    return near;
  }

  private Node node(ClassDef type, int maxLines) {
    List<String> lines = new ArrayList<>();
    for (PropertyDef property : type.properties()) {
      if (lines.size() >= maxLines) {
        if (maxLines > 0) {
          lines.add("… and %d more".formatted(type.properties().size() - maxLines));
        }
        break;
      }
      lines.add(line(property));
    }
    return new Node(
        type.id(),
        used.contains(type.id()) ? Kind.CLASS : Kind.UNUSED_CLASS,
        type.name(),
        used.contains(type.id()) ? "" : "Not used in this file",
        List.copyOf(lines),
        List.of(),
        false,
        false);
  }

  private String line(PropertyDef property) {
    String optional = property.optional() ? " [0..1]" : "";
    MetaDictionary.Reference reference = dictionary.reference(property);
    if (reference != null) {
      String verb = reference.strong() ? "owns " : "refers to ";
      String many = reference.many() ? "many " : "";
      return property.name() + ": " + verb + many + reference.target().name() + optional;
    }
    TypeDef type = dictionary.typeDef(property.type());
    return property.name() + ": " + (type == null ? "unknown type" : type.name()) + optional;
  }
}
