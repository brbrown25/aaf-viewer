package com.bbrownsound.aafviewer.app;

import com.bbrownsound.aafviewer.core.AafObject;
import com.bbrownsound.aafviewer.core.AafProperty;
import java.util.List;
import javafx.collections.ObservableList;
import javafx.scene.control.TreeItem;

/** The rows of the metadata tree. */
final class Rows {

  /** An object, or a property of one. */
  sealed interface Row {
    String name();

    String value();

    String type();

    /** The object the row is, or belongs to. */
    AafObject object();
  }

  record ObjectRow(AafObject object) implements Row {
    @Override
    public String name() {
      return object.className();
    }

    @Override
    public String value() {
      return object
          .text("Name")
          .or(() -> object.text("SlotName"))
          .or(() -> object.text("URLString"))
          .orElse("");
    }

    @Override
    public String type() {
      return "Object";
    }
  }

  record PropertyRow(AafObject object, AafProperty property) implements Row {
    @Override
    public String name() {
      return property.name();
    }

    @Override
    public String value() {
      if (property.form().isStrong()) {
        int count = property.children().size();
        return count == 1 ? "1 object" : count + " objects";
      }
      return Display.value(property.value());
    }

    @Override
    public String type() {
      return property.typeName().orElse("");
    }
  }

  /** A row that makes the rows below it when they are first needed. */
  static final class Item extends TreeItem<Row> {

    private boolean filled;

    Item(Row row) {
      super(row);
    }

    @Override
    public boolean isLeaf() {
      return switch (getValue()) {
        case ObjectRow o -> o.object().properties().isEmpty();
        case PropertyRow p -> p.property().children().isEmpty();
      };
    }

    @Override
    public ObservableList<TreeItem<Row>> getChildren() {
      ObservableList<TreeItem<Row>> children = super.getChildren();
      if (!filled) {
        filled = true;
        children.setAll(below(getValue()));
      }
      return children;
    }

    private static List<Item> below(Row row) {
      return switch (row) {
        case ObjectRow o ->
            o.object().properties().stream()
                .map(p -> new Item(new PropertyRow(o.object(), p)))
                .toList();
        case PropertyRow p ->
            p.property().children().stream().map(c -> new Item(new ObjectRow(c))).toList();
      };
    }
  }

  private Rows() {}
}
