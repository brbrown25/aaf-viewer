package com.bbrownsound.aafviewer.core.graph;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bbrownsound.aafviewer.core.AafFile;
import com.bbrownsound.aafviewer.core.AafObject;
import com.bbrownsound.aafviewer.core.Samples;
import com.bbrownsound.aafviewer.core.graph.Graph.Edge;
import com.bbrownsound.aafviewer.core.graph.Graph.Kind;
import com.bbrownsound.aafviewer.core.graph.Graph.Link;
import com.bbrownsound.aafviewer.core.graph.Graph.Node;
import com.bbrownsound.aafviewer.core.timeline.MobIndex;
import java.io.IOException;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class ConnectionsTest {

  @Test
  void followsASequenceToItsFiles() throws IOException {
    try (AafFile file = AafFile.open(Samples.MULTITRACK)) {
      MobIndex mobs = new MobIndex(file);
      AafObject sequence = mobs.main().orElseThrow();
      Graph graph = new Connections(mobs).from(sequence, Set.of(), false);

      Node first = graph.nodes().getFirst();
      assertEquals(sequence, first.key());
      assertEquals(Kind.SEQUENCE, first.kind());
      assertTrue(first.expandable());
      assertFalse(first.expanded());
      Map<Kind, Long> kinds =
          graph.nodes().stream().collect(Collectors.groupingBy(Node::kind, Collectors.counting()));
      assertEquals(Map.of(Kind.SEQUENCE, 1L, Kind.CLIP, 5L, Kind.SOURCE, 21L), kinds);
      assertTrue(graph.edges().stream().allMatch(e -> e.link() == Link.SOURCE));
      assertEquals(5, graph.edges().stream().filter(e -> e.from() == sequence).count());
      assertEquals(51, references(graph, Link.SOURCE));
    }
  }

  @Test
  void startsAnywhere() throws IOException {
    try (AafFile file = AafFile.open(Samples.MULTITRACK)) {
      MobIndex mobs = new MobIndex(file);
      AafObject clip =
          mobs.mobs().stream().filter(m -> m.isA("MasterMob")).findFirst().orElseThrow();
      Graph graph = new Connections(mobs).from(clip, Set.of(), false);
      assertEquals(clip, graph.nodes().getFirst().key());
      assertTrue(graph.nodes().stream().noneMatch(n -> n.kind() == Kind.SEQUENCE));
      assertTrue(graph.nodes().size() > 2);
    }
  }

  @Test
  void openingShowsOneLevelAtATime() throws IOException {
    try (AafFile file = AafFile.open(Samples.MULTITRACK)) {
      MobIndex mobs = new MobIndex(file);
      Connections connections = new Connections(mobs);
      AafObject sequence = mobs.main().orElseThrow();
      List<AafObject> tracks = sequence.children("Slots");

      Node open = connections.from(sequence, Set.of(sequence), false).nodes().getFirst();
      assertTrue(open.expanded());
      assertEquals(tracks, open.children().stream().map(Node::key).toList());

      Graph deeper = connections.from(sequence, Set.of(sequence, tracks.getFirst()), false);
      AafObject segment = tracks.getFirst().children("Segment").getFirst();
      assertTrue(
          deeper.edges().contains(new Edge(tracks.getFirst(), segment, Link.OWNS, "Segment", 1)));
      // The notes that Avid adds to every object are left out.
      assertTrue(deeper.allNodes().noneMatch(n -> n.subtitle().equals("TaggedValue")));
    }
  }

  /** The numbers are those of aaf2dot, the program behind the AAF SDK's own viewer. */
  @Test
  void showsTheSameObjectsAndLinksAsTheOldViewer() throws IOException {
    try (AafFile file = AafFile.open(Samples.MULTITRACK)) {
      Graph graph = everything(file);
      Map<String, Long> classes =
          graph
              .allNodes()
              .map(n -> ((AafObject) n.key()).className())
              .collect(Collectors.groupingBy(Function.identity(), Collectors.counting()));
      assertEquals(558, graph.allNodes().count());
      assertEquals(288, classes.get("ControlPoint"));
      assertEquals(69, classes.get("SourceClip"));
      assertEquals(66, classes.get("TimelineMobSlot"));
      assertEquals(21, classes.get("NetworkLocator"));
      assertEquals(51, references(graph, Link.SOURCE));
      assertEquals(4, references(graph, Link.REFERS));
      assertFalse(graph.cut());
    }
    try (AafFile file = AafFile.open(Samples.TRANSITIONS)) {
      Graph graph = everything(file);
      assertEquals(642, graph.allNodes().count());
      assertEquals(36, references(graph, Link.SOURCE));
    }
  }

  @Test
  void definitionsAreOptional() throws IOException {
    try (AafFile file = AafFile.open(Samples.MULTITRACK)) {
      MobIndex mobs = new MobIndex(file);
      AafObject sequence = mobs.main().orElseThrow();
      Graph graph = new Connections(mobs).from(sequence, Connections.withContents(sequence), true);
      List<String> definitions =
          graph.nodes().stream().filter(n -> n.kind() == Kind.DEFINITION).map(Node::title).toList();
      assertTrue(definitions.contains("Picture"), definitions::toString);
      assertTrue(graph.edges().stream().anyMatch(e -> e.label().equals("DataDefinition")));
    }
  }

  @Test
  void everyLineOfEverySampleJoinsTwoBoxes() throws IOException {
    for (var sample : Samples.healthy()) {
      try (AafFile file = AafFile.open(sample)) {
        Graph graph = everything(file);
        Set<Object> keys = graph.allNodes().map(Node::key).collect(Collectors.toSet());
        assertEquals(graph.allNodes().count(), keys.size(), sample::toString);
        for (Edge edge : graph.edges()) {
          assertTrue(keys.contains(edge.from()) && keys.contains(edge.to()), sample::toString);
        }
      }
    }
  }

  private static Graph everything(AafFile file) {
    MobIndex mobs = new MobIndex(file);
    Set<AafObject> open = new HashSet<>();
    mobs.mobs().forEach(m -> open.addAll(Connections.withContents(m)));
    return new Connections(mobs).from(null, open, false);
  }

  private static int references(Graph graph, Link link) {
    return graph.edges().stream().filter(e -> e.link() == link).mapToInt(Edge::count).sum();
  }
}
