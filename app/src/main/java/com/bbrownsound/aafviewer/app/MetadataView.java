package com.bbrownsound.aafviewer.app;

import com.bbrownsound.aafviewer.app.Rows.Item;
import com.bbrownsound.aafviewer.app.Rows.ObjectRow;
import com.bbrownsound.aafviewer.app.Rows.PropertyRow;
import com.bbrownsound.aafviewer.app.Rows.Row;
import com.bbrownsound.aafviewer.core.AafObject;
import com.bbrownsound.aafviewer.core.AafProperty;
import com.bbrownsound.aafviewer.core.AafValue;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Function;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.ToolBar;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeTableColumn;
import javafx.scene.control.TreeTableView;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.BorderPane;

/** The whole file as a tree of objects and properties, just as it is stored. */
final class MetadataView extends BorderPane {

  private final TreeTableView<Row> table = new TreeTableView<>();
  private final TextField search = new TextField();
  private final Label result = new Label();
  private final Consumer<AafObject> onSelect;
  private AafObject root;
  private boolean revealing;

  MetadataView(Consumer<AafObject> onSelect) {
    this.onSelect = onSelect;
    table.setId("metadata-table");
    table.setShowRoot(false);
    table.setColumnResizePolicy(TreeTableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
    table.getColumns().add(column("Name", 420, Row::name));
    table.getColumns().add(column("Value", 300, Row::value));
    table.getColumns().add(column("Type", 100, Row::type));
    table
        .getSelectionModel()
        .selectedItemProperty()
        .addListener((o, was, is) -> {
          if (is != null && !revealing) {
            onSelect.accept(is.getValue().object());
          }
        });
    table.setOnMouseClicked(e -> {
      if (e.getButton() == MouseButton.PRIMARY && e.getClickCount() == 2) {
        followReference();
      }
    });

    search.setId("metadata-search");
    search.setPromptText("Find a name or value");
    search.setPrefColumnCount(24);
    search.setOnAction(e -> findNext());
    Button next = new Button("Find next");
    next.setOnAction(e -> findNext());
    setTop(new ToolBar(search, next, result));
    setCenter(table);
  }

  private static TreeTableColumn<Row, String> column(
      String title, double width, Function<Row, String> text) {
    TreeTableColumn<Row, String> column = new TreeTableColumn<>(title);
    column.setPrefWidth(width);
    column.setSortable(false);
    column.setCellValueFactory(
        cell -> new ReadOnlyStringWrapper(text.apply(cell.getValue().getValue())));
    return column;
  }

  /** Shows a file's tree, or nothing when the root is null. */
  void show(AafObject newRoot) {
    root = newRoot;
    result.setText("");
    if (root == null) {
      table.setRoot(null);
      return;
    }
    Item top = new Item(new ObjectRow(root));
    top.setExpanded(true);
    table.setRoot(top);
    // The header is what people look for. The dictionary next to it stays closed.
    top.getChildren().stream()
        .filter(i -> i.getValue().name().equals("Header"))
        .forEach(MetadataView::open);
  }

  private static void open(TreeItem<Row> item) {
    item.setExpanded(true);
    item.getChildren().forEach(c -> c.setExpanded(true));
  }

  Row selected() {
    TreeItem<Row> item = table.getSelectionModel().getSelectedItem();
    return item == null ? null : item.getValue();
  }

  /** Opens the tree down to an object and selects it. */
  void reveal(AafObject object) {
    Row current = selected();
    if (root != null && object != null && (current == null || current.object() != object)) {
      reveal(object, null);
    }
  }

  private void reveal(AafObject object, AafProperty property) {
    // Opening rows moves the table's selection about, which must not count as a choice.
    boolean outer = revealing;
    revealing = true;
    try {
      select(object, property);
    } finally {
      revealing = outer;
    }
  }

  private void select(AafObject object, AafProperty property) {
    List<AafObject> path = new ArrayList<>();
    for (AafObject o = object; o != null && o != root; o = o.parent()) {
      path.addFirst(o);
    }
    TreeItem<Row> item = table.getRoot();
    for (AafObject step : path) {
      TreeItem<Row> found = null;
      for (TreeItem<Row> candidate : item.getChildren()) {
        if (candidate.getValue() instanceof PropertyRow p
            && p.property().children().contains(step)) {
          item.setExpanded(true);
          candidate.setExpanded(true);
          found =
              candidate.getChildren().stream()
                  .filter(c -> c.getValue().object() == step)
                  .findFirst()
                  .orElse(null);
          break;
        }
      }
      if (found == null) {
        return;
      }
      item = found;
    }
    item.setExpanded(true);
    if (property != null) {
      item =
          item.getChildren().stream()
              .filter(c -> c.getValue() instanceof PropertyRow p && p.property() == property)
              .findFirst()
              .orElse(item);
    }
    table.getSelectionModel().select(item);
    table.scrollTo(Math.max(0, table.getRow(item) - 4));
  }

  /** Goes from a reference to the object it points at. */
  private void followReference() {
    if (selected() instanceof PropertyRow p
        && p.property().value() instanceof AafValue.References references) {
      references.targets().stream()
          .map(AafValue.Reference::target)
          .filter(t -> t != null)
          .findFirst()
          .ifPresent(onSelect);
    }
  }

  /** Selects the next row, in file order, that contains the search text. */
  void findNext() {
    String wanted = search.getText().strip().toLowerCase(Locale.ROOT);
    if (root == null || wanted.isEmpty()) {
      return;
    }
    List<Row> rows = new ArrayList<>();
    collect(root, rows);
    int start = rows.indexOf(selected());
    for (int i = 1; i <= rows.size(); i++) {
      Row row = rows.get((start + i) % rows.size());
      if (matches(row, wanted)) {
        result.setText("");
        reveal(row.object(), row instanceof PropertyRow p ? p.property() : null);
        onSelect.accept(row.object());
        return;
      }
    }
    result.setText("Not found");
  }

  private static boolean matches(Row row, String wanted) {
    return row.name().toLowerCase(Locale.ROOT).contains(wanted)
        || row.value().toLowerCase(Locale.ROOT).contains(wanted);
  }

  private static void collect(AafObject object, List<Row> rows) {
    rows.add(new ObjectRow(object));
    for (AafProperty property : object.properties()) {
      rows.add(new PropertyRow(object, property));
      property.children().forEach(c -> collect(c, rows));
    }
  }
}
