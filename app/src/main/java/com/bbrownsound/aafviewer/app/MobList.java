package com.bbrownsound.aafviewer.app;

import com.bbrownsound.aafviewer.core.AafObject;
import java.util.List;
import java.util.function.Consumer;
import javafx.scene.control.TreeCell;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;

/** Lists the mobs in a file, grouped into sequences, clips and sources. */
final class MobList extends TreeView<Object> {

  private boolean revealing;

  MobList(Consumer<AafObject> onSelect) {
    setId("mob-list");
    setShowRoot(false);
    setCellFactory(tree ->
        new TreeCell<>() {
          @Override
          protected void updateItem(Object item, boolean empty) {
            super.updateItem(item, empty);
            setText(empty ? null : item instanceof AafObject mob ? Display.mob(mob) : "" + item);
          }
        });
    getSelectionModel()
        .selectedItemProperty()
        .addListener((o, was, is) -> {
          if (!revealing && is != null && is.getValue() instanceof AafObject mob) {
            onSelect.accept(mob);
          }
        });
  }

  void show(List<AafObject> mobs) {
    TreeItem<Object> root = new TreeItem<>();
    add(root, "Sequences", mobs.stream().filter(m -> m.isA("CompositionMob")).toList(), true);
    add(root, "Master clips", mobs.stream().filter(m -> m.isA("MasterMob")).toList(), true);
    add(root, "Files, tapes and other sources", sources(mobs), false);
    setRoot(root);
  }

  private static List<AafObject> sources(List<AafObject> mobs) {
    return mobs.stream().filter(m -> !m.isA("CompositionMob") && !m.isA("MasterMob")).toList();
  }

  private static void add(
      TreeItem<Object> root, String name, List<AafObject> mobs, boolean expanded) {
    if (mobs.isEmpty()) {
      return;
    }
    TreeItem<Object> group = new TreeItem<>("%s (%d)".formatted(name, mobs.size()));
    group.setExpanded(expanded);
    mobs.forEach(m -> group.getChildren().add(new TreeItem<>(m)));
    root.getChildren().add(group);
  }

  /** Selects a mob without opening it again. */
  void reveal(AafObject mob) {
    if (getRoot() == null) {
      return;
    }
    for (TreeItem<Object> group : getRoot().getChildren()) {
      for (TreeItem<Object> item : group.getChildren()) {
        if (item.getValue() == mob) {
          revealing = true;
          group.setExpanded(true);
          getSelectionModel().select(item);
          revealing = false;
          return;
        }
      }
    }
  }
}
