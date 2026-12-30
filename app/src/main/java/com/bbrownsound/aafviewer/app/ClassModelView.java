package com.bbrownsound.aafviewer.app;

import com.bbrownsound.aafviewer.core.AafFile;
import com.bbrownsound.aafviewer.core.AafObject;
import com.bbrownsound.aafviewer.core.Auid;
import com.bbrownsound.aafviewer.core.ClassDef;
import com.bbrownsound.aafviewer.core.graph.ClassModel;
import com.bbrownsound.aafviewer.core.graph.ClassModel.Scope;
import com.bbrownsound.aafviewer.core.graph.Graph.Node;
import java.util.function.Consumer;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.Separator;
import javafx.scene.control.ToolBar;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.BorderPane;
import javafx.util.StringConverter;

/** The classes that the file describes: what each one extends, holds and points at. */
final class ClassModelView extends BorderPane {

  private final Consumer<AafObject> onSelect;
  private final Label status = new Label();
  private final ComboBox<Scope> scope = new ComboBox<>();
  private final CheckBox properties = new CheckBox("Properties");
  private final CheckBox references = new CheckBox("References");
  private final GraphView graph = new GraphView(this::selected, this::focus, this::say);
  private AafFile file;
  private ClassModel model;
  private ClassDef focus;
  private boolean stale;

  ClassModelView(Consumer<AafObject> onSelect) {
    this.onSelect = onSelect;
    graph.canvas().setId("classes-canvas");
    scope.setId("classes-scope");
    scope.getItems().addAll(Scope.values());
    scope.setValue(Scope.USED);
    scope.setConverter(
        new StringConverter<>() {
          @Override
          public String toString(Scope value) {
            return switch (value) {
              case USED -> "Classes used in this file";
              case ALL -> "All classes it describes";
              case AROUND -> "Around the selected class";
              case null -> "";
            };
          }

          @Override
          public Scope fromString(String text) {
            throw new UnsupportedOperationException();
          }
        });
    scope.setOnAction(e -> refresh());
    properties.setId("classes-properties");
    properties.setTooltip(new Tooltip("List the properties that each class adds"));
    properties.setOnAction(e -> refresh());
    references.setId("classes-references");
    references.setTooltip(new Tooltip("Show which classes own, or point at, which others"));
    references.setOnAction(e -> refresh());
    setTop(
        new ToolBar(
            Buttons.make("−", "Zoom out", () -> graph.zoom(1 / 1.5)),
            Buttons.make("+", "Zoom in", () -> graph.zoom(1.5)),
            Buttons.make("Fit", "Show the whole diagram", graph::fit),
            new Separator(),
            scope,
            properties,
            references));
    setCenter(graph);
    status.getStyleClass().add("status");
    status.setMaxWidth(Double.MAX_VALUE);
    setBottom(status);
  }

  GraphView graph() {
    return graph;
  }

  /** Shows the classes of a file, or nothing when it is null. */
  void show(AafFile newFile) {
    file = newFile;
    model = null;
    focus = null;
    graph.clear();
    scope.setValue(Scope.USED);
    stale = true;
  }

  /** Draws the diagram if the view is shown for the first time since a file was opened. */
  void refreshIfStale() {
    if (stale) {
      refresh();
    }
  }

  private void refresh() {
    if (file == null || getScene() == null) {
      return;
    }
    stale = false;
    if (model == null) {
      model = new ClassModel(file);
    }
    boolean around = scope.getValue() == Scope.AROUND;
    if (around && focus == null) {
      graph.clear();
      status.setText("Select an object or a class first.");
      return;
    }
    // One class has room for its details. A diagram of all of them does not.
    graph.show(
        model.of(
            scope.getValue(),
            focus,
            around || properties.isSelected(),
            around || references.isSelected()),
        null);
    properties.setDisable(around);
    references.setDisable(around);
  }

  private void say(String message) {
    status.setText(
        message.isEmpty()
            ? "A hollow arrow points at the class that is extended. Double-click a class to see what it is linked to."
            : message);
  }

  private void selected(Node node) {
    if (node.key() instanceof Auid id) {
      focus = file.dictionary().classDef(id);
      file.definitionOf(focus).ifPresent(onSelect);
    }
  }

  private void focus(Node node) {
    if (node.key() instanceof Auid id) {
      focus = file.dictionary().classDef(id);
      if (scope.getValue() == Scope.AROUND) {
        refresh();
      } else {
        scope.setValue(Scope.AROUND);
      }
    }
  }

  /** Marks the class of an object, or the class that the object is the definition of. */
  void highlight(AafObject object) {
    if (object == null || file == null) {
      return;
    }
    ClassDef type = file.classDescribedBy(object).or(object::classDef).orElse(null);
    if (type != null && !type.equals(focus)) {
      focus = type;
      stale |= scope.getValue() == Scope.AROUND;
      graph.highlight(type.id());
    }
  }
}
