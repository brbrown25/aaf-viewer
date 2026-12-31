package com.bbrownsound.aafviewer.app;

import com.bbrownsound.aafviewer.core.AafObject;
import com.bbrownsound.aafviewer.core.AafProperty;
import com.bbrownsound.aafviewer.core.audio.ClipSound;
import com.bbrownsound.aafviewer.core.timeline.MobInfo;
import java.util.function.Consumer;
import java.util.function.Function;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/** Explains the selected object and lists its properties. */
final class Inspector extends VBox {

  private final Label title = new Label();
  private final Label type = new Label();
  private final Label explanation = new Label();
  private final Label sound = new Label();
  private final Button open = new Button();
  private final TableView<AafProperty> properties = new TableView<>();
  private AafObject target;

  /**
   * Makes an empty inspector.
   *
   * @param openMob shows a mob on the timeline
   */
  Inspector(Consumer<AafObject> openMob) {
    getStyleClass().add("inspector");
    title.setId("inspector-title");
    title.getStyleClass().add("title");
    type.getStyleClass().add("faint");
    explanation.setId("inspector-explanation");
    title.setWrapText(true);
    explanation.setWrapText(true);
    explanation.setMinHeight(USE_PREF_SIZE);
    sound.setId("inspector-sound");
    sound.setWrapText(true);
    sound.setMinHeight(USE_PREF_SIZE);
    sound.managedProperty().bind(sound.visibleProperty());
    open.setId("inspector-open");
    type.setId("inspector-type");
    open.setOnAction(e -> openMob.accept(target));
    open.managedProperty().bind(open.visibleProperty());
    properties.setPlaceholder(new Label("No properties"));
    properties.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
    properties.getColumns().add(column("Property", 130, AafProperty::name));
    properties.getColumns().add(column("Value", 190, Inspector::value));
    VBox.setVgrow(properties, Priority.ALWAYS);
    getChildren().addAll(title, type, explanation, sound, open, properties);
    show(null, null, null);
  }

  private static TableColumn<AafProperty, String> column(
      String name, double width, Function<AafProperty, String> text) {
    TableColumn<AafProperty, String> column = new TableColumn<>(name);
    column.setPrefWidth(width);
    column.setSortable(false);
    column.setCellValueFactory(cell -> new ReadOnlyStringWrapper(text.apply(cell.getValue())));
    return column;
  }

  private static String value(AafProperty property) {
    return Display.value(property.value());
  }

  /**
   * Shows an object.
   *
   * @param object the object, or null for none
   * @param document the file it is in
   * @param shown the mob that is on the timeline
   */
  void show(AafObject object, Document document, AafObject shown) {
    target = null;
    sound.setText(
        object == null ? "" : document.sounds().of(object).map(ClipSound::describe).orElse(""));
    sound.setVisible(!sound.getText().isEmpty());
    if (object == null) {
      title.setText("Nothing selected");
      type.setText("");
      explanation.setText("Click a block, a track or a mob to see what it is.");
      properties.getItems().clear();
    } else {
      boolean mob = object.isA("Mob");
      title.setText(document.name(object));
      type.setText((mob ? MobInfo.role(object) + " · " : "") + "AAF class " + object.className());
      // For the definition of a class, what that class is for says more.
      explanation.setText(
          document
              .file()
              .classDescribedBy(object)
              .map(Explanations::of)
              .orElseGet(() -> Explanations.of(object)));
      properties.getItems().setAll(object.properties());
      target = mob ? object : document.mobs().sourceOf(object).orElse(null);
      open.setText(mob ? "Show on its own timeline" : "Go to the source");
    }
    open.setVisible(target != null && target != shown && !target.children("Slots").isEmpty());
  }
}
