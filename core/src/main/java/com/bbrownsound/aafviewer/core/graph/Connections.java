package com.bbrownsound.aafviewer.core.graph;

import com.bbrownsound.aafviewer.core.AafObject;
import com.bbrownsound.aafviewer.core.AafProperty;
import com.bbrownsound.aafviewer.core.AafValue;
import com.bbrownsound.aafviewer.core.MobId;
import com.bbrownsound.aafviewer.core.graph.Graph.Edge;
import com.bbrownsound.aafviewer.core.graph.Graph.Kind;
import com.bbrownsound.aafviewer.core.graph.Graph.Link;
import com.bbrownsound.aafviewer.core.graph.Graph.Node;
import com.bbrownsound.aafviewer.core.timeline.MobIndex;
import com.bbrownsound.aafviewer.core.timeline.MobInfo;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * How the mobs of a file are connected: which clips a sequence uses, which files those come from,
 * and so on. A mob can be opened to show the objects it is made of.
 */
public final class Connections {

  /** More boxes than this are too many to read, and slow to arrange. */
  public static final int MAX_NODES = 1500;

  /** Notes that applications add to nearly every object. They would hide everything else. */
  private static final Set<String> HIDDEN = Set.of("TaggedValue", "KLVData");

  private static final Set<String> SHOWN_ELSEWHERE =
      Set.of("Name", "SlotName", "MobID", "SourceID", "CreationTime", "LastModified");

  private static final int MAX_LINES = 5;
  private static final int MAX_LINE = 44;

  private final MobIndex mobs;
  private final int limit;
  private final Map<AafObject, List<AafObject>> references = new HashMap<>();

  public Connections(MobIndex mobs) {
    this(mobs, MAX_NODES);
  }

  Connections(MobIndex mobs, int limit) {
    this.mobs = mobs;
    this.limit = limit;
  }

  /**
   * Makes the diagram.
   *
   * @param start the mob to follow the references from, or null for every mob in the file
   * @param open the objects whose contents to show
   * @param definitions whether to show the definitions that the visible objects point at
   */
  public Graph from(AafObject start, Set<AafObject> open, boolean definitions) {
    return new Builder(open).build(start, definitions);
  }

  /** What an object owns, without the notes that applications add. */
  public static List<AafObject> contents(AafObject object) {
    return object.properties().stream()
        .flatMap(p -> p.children().stream())
        .filter(c -> HIDDEN.stream().noneMatch(c::isA))
        .toList();
  }

  /** An object and everything below it that has contents, up to the number that can be shown. */
  public static Set<AafObject> withContents(AafObject object) {
    Set<AafObject> all = new LinkedHashSet<>();
    Deque<AafObject> next = new ArrayDeque<>(List.of(object));
    while (!next.isEmpty() && all.size() < MAX_NODES) {
      AafObject current = next.remove();
      List<AafObject> contents = contents(current);
      if (!contents.isEmpty()) {
        all.add(current);
        next.addAll(contents);
      }
    }
    return all;
  }

  /** The objects in a mob that refer to another mob, or to one that is not in the file. */
  private List<AafObject> references(AafObject mob) {
    return references.computeIfAbsent(
        mob,
        m -> {
          List<AafObject> found = new ArrayList<>();
          collect(m, found);
          return found;
        });
  }

  private static void collect(AafObject object, List<AafObject> found) {
    if (sourceId(object) != null) {
      found.add(object);
    }
    object.properties().forEach(p -> p.children().forEach(c -> collect(c, found)));
  }

  private static MobId sourceId(AafObject object) {
    return object.value("SourceID").orElse(null) instanceof AafValue.MobIdValue(var id)
            && !id.isZero()
        ? id
        : null;
  }

  /** The layer that a scope reference shows, or null for any other object. */
  private static AafObject layerBelow(AafObject object) {
    if (!object.isA("ScopeReference")
        || !(object.value("RelativeScope").orElse(null) instanceof AafValue.IntegerValue scopes)
        || !(object.value("RelativeSlot").orElse(null) instanceof AafValue.IntegerValue slots)) {
      return null;
    }
    long up = scopes.value();
    AafObject layer = object;
    for (AafObject scope = object.parent(); scope != null; scope = scope.parent()) {
      if (scope.isA("NestedScope") && up-- == 0) {
        List<AafObject> layers = scope.children("Slots");
        long at = layers.indexOf(layer) - slots.value();
        return at >= 0 && at < layers.size() ? layers.get((int) at) : null;
      }
      layer = scope;
    }
    return null;
  }

  private final class Builder {

    private final Set<AafObject> open;
    private final Set<AafObject> shown = new LinkedHashSet<>();
    private final Map<List<Object>, Edge> edges = new LinkedHashMap<>();
    private boolean cut;

    Builder(Set<AafObject> open) {
      this.open = open;
    }

    Graph build(AafObject start, boolean definitions) {
      List<Node> nodes = new ArrayList<>();
      Collection<AafObject> all = start == null ? mobs.mobs() : reachable(start);
      List<AafObject> used = all.stream().limit(limit).toList();
      cut = used.size() < all.size();
      shown.addAll(used);
      for (AafObject mob : used) {
        nodes.add(mobNode(mob));
      }
      Map<MobId, Node> missing = new LinkedHashMap<>();
      for (AafObject mob : used) {
        for (AafObject reference : references(mob)) {
          AafObject from = nearestShown(reference);
          AafObject to = mobs.sourceOf(reference).orElse(null);
          if (to == null) {
            MobId id = sourceId(reference);
            missing.computeIfAbsent(id, Builder::missing);
            link(from, id, Link.SOURCE, "");
          } else if (shown.contains(to)) {
            AafObject slot = mobs.sourceSlotOf(reference).filter(shown::contains).orElse(to);
            link(from, slot, Link.SOURCE, "");
          }
        }
      }
      for (AafObject object : List.copyOf(shown)) {
        AafObject layer = layerBelow(object);
        if (layer != null && shown.contains(layer)) {
          link(object, layer, Link.REFERS, "shows");
        }
      }
      nodes.addAll(missing.values());
      if (definitions) {
        nodes.addAll(definitions());
      }
      return new Graph(List.copyOf(nodes), List.copyOf(edges.values()), cut);
    }

    private Set<AafObject> reachable(AafObject start) {
      Set<AafObject> found = new LinkedHashSet<>(List.of(start));
      Deque<AafObject> next = new ArrayDeque<>(found);
      while (!next.isEmpty()) {
        for (AafObject reference : references(next.remove())) {
          mobs.sourceOf(reference).filter(found::add).ifPresent(next::add);
        }
      }
      return found;
    }

    private AafObject nearestShown(AafObject object) {
      AafObject current = object;
      while (!shown.contains(current)) {
        current = current.parent();
      }
      return current;
    }

    private void link(Object from, Object to, Link link, String label) {
      edges.merge(
          List.of(from, to, link, label),
          new Edge(from, to, link, label, 1),
          (a, b) -> new Edge(from, to, link, label, a.count() + 1));
    }

    private Node mobNode(AafObject mob) {
      Kind kind =
          mob.isA("CompositionMob")
              ? Kind.SEQUENCE
              : mob.isA("MasterMob") ? Kind.CLIP : Kind.SOURCE;
      String name = MobInfo.name(mob);
      List<String> file =
          MobInfo.fileName(mob)
              .filter(f -> !f.equals(name))
              .map(f -> List.of(cut(f)))
              .orElse(List.of());
      List<Node> inside = new ArrayList<>();
      if (open.contains(mob)) {
        for (AafObject child : contents(mob)) {
          add(child, inside);
        }
      }
      return new Node(
          mob,
          kind,
          name,
          MobInfo.role(mob),
          file,
          List.copyOf(inside),
          !contents(mob).isEmpty(),
          !inside.isEmpty());
    }

    /** Adds an object and, if it is open, what it owns. */
    private boolean add(AafObject object, List<Node> into) {
      if (shown.size() >= limit) {
        cut = true;
        return false;
      }
      shown.add(object);
      List<AafObject> contents = contents(object);
      boolean expanded = open.contains(object) && !contents.isEmpty();
      String name = mobs.name(object);
      into.add(
          new Node(
              object,
              Kind.OBJECT,
              name,
              name.equals(object.className()) ? "" : object.className(),
              lines(object),
              List.of(),
              !contents.isEmpty(),
              expanded));
      if (expanded) {
        for (AafProperty property : object.properties()) {
          for (AafObject child : property.children()) {
            if (contents.contains(child) && add(child, into)) {
              link(object, child, Link.OWNS, property.name());
            }
          }
        }
      }
      return true;
    }

    private static Node missing(MobId id) {
      return new Node(
          id,
          Kind.MISSING,
          "Not in this file",
          "Missing source",
          List.of(id.material().toString()),
          List.of(),
          false,
          false);
    }

    private List<Node> definitions() {
      Map<AafObject, Node> found = new LinkedHashMap<>();
      for (AafObject object : List.copyOf(shown)) {
        for (AafProperty property : object.properties()) {
          if (!property.form().isStrong()
              && property.value() instanceof AafValue.References(var targets)) {
            for (AafValue.Reference reference : targets) {
              AafObject target = reference.target();
              if (target != null) {
                found.computeIfAbsent(target, this::definition);
                link(object, target, Link.REFERS, property.name());
              }
            }
          }
        }
      }
      return List.copyOf(found.values());
    }

    private Node definition(AafObject object) {
      return new Node(
          object,
          Kind.DEFINITION,
          mobs.name(object),
          object.className(),
          List.of(),
          List.of(),
          false,
          false);
    }

    private static List<String> lines(AafObject object) {
      List<String> lines = new ArrayList<>();
      for (AafProperty property : object.properties()) {
        if (property.form().isStrong()
            || SHOWN_ELSEWHERE.contains(property.name())
            || property.value() instanceof AafValue.References) {
          continue;
        }
        if (lines.size() == MAX_LINES) {
          lines.add("…");
          break;
        }
        lines.add(cut(property.toString().replaceAll("\\R", " ")));
      }
      return List.copyOf(lines);
    }

    private static String cut(String text) {
      return text.length() > MAX_LINE ? text.substring(0, MAX_LINE - 1) + "…" : text;
    }
  }
}
