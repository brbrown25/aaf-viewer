package com.bbrownsound.aafviewer.core.graph;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bbrownsound.aafviewer.core.AafFile;
import com.bbrownsound.aafviewer.core.ClassDef;
import com.bbrownsound.aafviewer.core.Samples;
import com.bbrownsound.aafviewer.core.graph.ClassModel.Scope;
import com.bbrownsound.aafviewer.core.graph.Graph.Kind;
import com.bbrownsound.aafviewer.core.graph.Graph.Link;
import com.bbrownsound.aafviewer.core.graph.Graph.Node;
import java.io.IOException;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ClassModelTest {

  private AafFile file;
  private ClassModel model;

  @BeforeEach
  void open() throws IOException {
    file = AafFile.open(Samples.MULTITRACK);
    model = new ClassModel(file);
  }

  @AfterEach
  void close() throws IOException {
    file.close();
  }

  /** The numbers are those of aafmeta2dot, the program behind the AAF SDK's own viewer. */
  @Test
  void showsTheSameLinksAsTheOldViewer() {
    Graph all = model.of(Scope.ALL, null, true, true);
    assertEquals(78, links(all, Link.EXTENDED_BY));
    assertEquals(52, links(all, Link.OWNS));
    assertEquals(23, links(all, Link.REFERS));
  }

  @Test
  void leavesOutClassesThatAreNotUsed() {
    Graph used = model.of(Scope.USED, null, false, false);
    List<String> names = used.nodes().stream().map(Node::title).toList();
    assertTrue(names.containsAll(List.of("CompositionMob", "Mob", "InterchangeObject")));
    assertFalse(names.contains("TapeDescriptor"));
    assertTrue(used.nodes().stream().allMatch(n -> n.kind() == Kind.CLASS && n.lines().isEmpty()));
    assertEquals(0, links(used, Link.OWNS));
  }

  @Test
  void showsWhatOneClassIsLinkedTo() {
    Graph around = model.of(Scope.AROUND, type("MobSlot"), true, true);
    List<String> names = around.nodes().stream().map(Node::title).toList();
    assertTrue(
        names.containsAll(
            List.of("InterchangeObject", "MobSlot", "TimelineMobSlot", "Segment", "Mob")),
        names::toString);
    assertFalse(names.contains("EssenceData"));
    Node slot =
        around.nodes().stream().filter(n -> n.title().equals("MobSlot")).findFirst().orElseThrow();
    assertTrue(slot.lines().contains("Segment: owns Segment"), slot.lines()::toString);
    Node mob =
        model.of(Scope.USED, null, true, false).nodes().stream()
            .filter(n -> n.title().equals("Mob"))
            .findFirst()
            .orElseThrow();
    assertTrue(mob.lines().contains("Slots: owns many MobSlot"), mob.lines()::toString);
  }

  @Test
  void aroundNothingIsEmpty() {
    assertTrue(model.of(Scope.AROUND, null, true, true).nodes().isEmpty());
  }

  @Test
  void aClassAndItsDefinitionLeadToEachOther() {
    ClassDef type = type("SourceClip");
    var definition = file.definitionOf(type).orElseThrow();
    assertEquals("ClassDefinition", definition.className());
    assertEquals(type, file.classDescribedBy(definition).orElseThrow());
    assertTrue(file.classDescribedBy(file.header()).isEmpty());
  }

  private ClassDef type(String name) {
    return file.dictionary().classes().stream()
        .filter(c -> c.name().equals(name))
        .findFirst()
        .orElseThrow();
  }

  private static long links(Graph graph, Link link) {
    return graph.edges().stream().filter(e -> e.link() == link).count();
  }
}
