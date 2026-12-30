package com.bbrownsound.aafviewer.app;

import com.bbrownsound.aafviewer.core.AafObject;
import com.bbrownsound.aafviewer.core.graph.Connections;
import com.bbrownsound.aafviewer.core.graph.Graph.Node;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Consumer;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.Separator;
import javafx.scene.control.ToolBar;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.BorderPane;

/** Which mobs use which: from the sequence, through its clips, to the files and tapes. */
final class ConnectionsView extends BorderPane {

  private final Consumer<AafObject> onSelect;
  private final Label status = new Label();
  private final CheckBox whole = new CheckBox("Whole file");
  private final CheckBox definitions = new CheckBox("Definitions");
  private final Set<AafObject> open = new HashSet<>();
  private final GraphView graph = new GraphView(this::selected, this::toggle, this::say);
  private Connections connections;
  private AafObject start;
  private AafObject highlighted;

  ConnectionsView(Consumer<AafObject> onSelect) {
    this.onSelect = onSelect;
    graph.canvas().setId("connections-canvas");
    graph.setOnArranged(this::mark);
    whole.setId("connections-whole");
    whole.setTooltip(
        new Tooltip("Show every mob in the file, not only those that this one leads to"));
    whole.setOnAction(e -> refresh(null));
    definitions.setId("connections-definitions");
    definitions.setTooltip(
        new Tooltip("Show the data kinds, effects and codecs that the visible objects point at"));
    definitions.setOnAction(e -> refresh(graph.selected()));
    setTop(
        new ToolBar(
            Buttons.make("−", "Zoom out", () -> graph.zoom(1 / 1.5)),
            Buttons.make("+", "Zoom in", () -> graph.zoom(1.5)),
            Buttons.make("Fit", "Show the whole diagram", graph::fit),
            new Separator(),
            Buttons.make("Open all", "Show everything inside the selected box", this::openAll),
            Buttons.make("Close all", "Show only the mobs", this::closeAll),
            new Separator(),
            whole,
            definitions));
    setCenter(graph);
    status.getStyleClass().add("status");
    status.setMaxWidth(Double.MAX_VALUE);
    setBottom(status);
  }

  GraphView graph() {
    return graph;
  }

  /** Shows what a mob leads to, or nothing when there is no file. */
  void show(Connections newConnections, AafObject mob) {
    if (newConnections == connections && mob == start) {
      return;
    }
    if (newConnections != connections) {
      open.clear();
      highlighted = null;
      graph.clear();
    }
    connections = newConnections;
    start = mob;
    refresh(null);
  }

  private void refresh(Object anchor) {
    if (connections != null && (start != null || whole.isSelected())) {
      graph.show(
          connections.from(whole.isSelected() ? null : start, open, definitions.isSelected()),
          anchor);
    } else {
      graph.clear();
    }
  }

  private void say(String message) {
    status.setText(
        message.isEmpty()
            ? "Lines lead from what is used to where it comes from. Click the arrow in a box to open it."
            : message);
  }

  private void selected(Node node) {
    if (node.key() instanceof AafObject object) {
      highlighted = object;
      onSelect.accept(object);
      say("");
    } else {
      status.setText("Something in this file uses a mob that was not saved with it.");
    }
  }

  /** Marks the box that stands for an object, or the nearest one that it is inside. */
  void highlight(AafObject object) {
    if (object == highlighted) {
      return;
    }
    highlighted = object;
    mark();
  }

  private void mark() {
    AafObject visible = highlighted;
    while (visible != null && !isShown(visible)) {
      visible = visible.parent();
    }
    graph.highlight(visible);
  }

  private boolean isShown(AafObject object) {
    return graph.currentLayout() != null && graph.currentLayout().find(object) != null;
  }

  private void toggle(Node node) {
    if (node.key() instanceof AafObject object && node.expandable()) {
      if (!open.remove(object)) {
        open.add(object);
      }
      refresh(object);
    }
  }

  private void openAll() {
    if (graph.selected() instanceof AafObject object) {
      open.addAll(Connections.withContents(object));
      refresh(object);
    } else {
      status.setText("Select a box first.");
    }
  }

  private void closeAll() {
    open.clear();
    refresh(null);
  }
}
