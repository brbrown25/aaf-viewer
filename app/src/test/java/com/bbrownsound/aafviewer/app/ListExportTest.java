package com.bbrownsound.aafviewer.app;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.scene.control.ButtonType;
import javafx.scene.control.DialogPane;
import javafx.scene.control.MenuBar;
import javafx.scene.control.MenuItem;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ListExportTest {

  private Path folder;

  @BeforeEach
  void useFolder(@TempDir Path empty) {
    folder = empty;
  }

  @BeforeAll
  static void startToolkit() throws Exception {
    Fx.start();
  }

  @Test
  void writesEachList() throws IOException {
    try (Document document = Document.open(Samples.MULTITRACK, "multitrack.aaf")) {
      assertTrue(write(document, ListExport.CLIPS).startsWith("\uFEFFTrack,Name,Start,End,"));
      assertTrue(write(document, ListExport.SOURCES).startsWith("\uFEFFKind,Name,File,Clips"));
      assertTrue(write(document, ListExport.MARKERS).contains("01:00:15:15,joshm,v1 red tech\r\n"));
      String page = write(document, ListExport.PAGE);
      assertTrue(page.contains("<h1>OTIO TEST - multitrack.Exported.01</h1>"));
      assertTrue(page.contains("<td>v3 cyan filler</td>"));
    }
  }

  @Test
  void anEmptyListSaysSo() throws IOException {
    Path sample = Samples.MULTITRACK.resolveSibling("../aaf-sdk/generated/CutsOnly.aaf");
    try (Document document = Document.open(sample, "CutsOnly.aaf")) {
      assertTrue(write(document, ListExport.PAGE).contains("<h2>Markers</h2>\n<p>None.</p>"));
    }
  }

  private String write(Document document, ListExport choice) throws IOException {
    Path target = folder.resolve("list." + choice.extension());
    choice.write(document, document.main().orElseThrow(), target);
    return Files.readString(target);
  }

  @Test
  void neverWritesOverAnAaf() throws IOException {
    Path aaf = Files.copy(Samples.MULTITRACK, folder.resolve("project.aaf"));
    Path disguised = Files.copy(aaf, folder.resolve("project.csv"));
    byte[] before = Files.readAllBytes(aaf);
    try (Document document = Document.open(disguised, "project")) {
      var mob = document.main().orElseThrow();
      assertThrows(IOException.class, () -> ListExport.CLIPS.write(document, mob, aaf));
      assertThrows(IOException.class, () -> ListExport.CLIPS.write(document, mob, disguised));
    }
    assertArrayEquals(before, Files.readAllBytes(aaf));
    assertArrayEquals(before, Files.readAllBytes(disguised));
  }

  @Test
  void theSuggestedNameIsAllowedEverywhere() {
    assertEquals("a_b_ c clips.csv", ListExport.CLIPS.fileName("a/b? c"));
  }

  @Test
  void theMenuOffersTheListsOfAnOpenFile() throws Exception {
    Stage stage = Fx.get(Stage::new);
    MainWindow window = Fx.get(() -> new MainWindow(stage, null));
    try {
      Fx.run(stage::show);
      assertTrue(Fx.get(() -> item(stage).isDisable()));
      Fx.run(() -> window.open(Samples.MULTITRACK));
      Fx.waitFor(() -> stage.getTitle().startsWith("multitrack"));
      assertFalse(Fx.get(() -> item(stage).isDisable()));

      // The dialog waits for an answer, so this must not wait for the dialog.
      Platform.runLater(() -> item(stage).fire());
      DialogPane choice = Fx.waitForValue(ListExportTest::dialog);
      assertTrue(choice.getHeaderText().contains("multitrack.Exported"));
      Fx.run(() -> choice.lookupButton(ButtonType.CANCEL).fireEvent(new ActionEvent()));
      Fx.waitFor(() -> dialog() == null);

      Path target = folder.resolve("clips.csv");
      Fx.run(() -> window.export(ListExport.CLIPS, target));
      assertTrue(Files.size(target) > 1000);
      Fx.run(() -> window.export(ListExport.CLIPS, folder.resolve("missing/clips.csv")));
      DialogPane message = Fx.waitForValue(ListExportTest::dialog);
      assertEquals("Could not export to clips.csv", message.getHeaderText());
      Fx.run(() -> message.getScene().getWindow().hide());

      Fx.run(window::closeDocument);
      assertTrue(Fx.get(() -> item(stage).isDisable()));
    } finally {
      Fx.run(() -> {
        window.closeDocument();
        stage.close();
      });
    }
  }

  private static MenuItem item(Stage stage) {
    return ((MenuBar) stage.getScene().getRoot().lookup(".menu-bar"))
        .getMenus().stream()
            .flatMap(m -> m.getItems().stream())
            .filter(i -> "Export Lists…".equals(i.getText()))
            .findFirst()
            .orElseThrow();
  }

  private static DialogPane dialog() {
    return Stage.getWindows().stream()
        .map(w -> w.getScene().getRoot())
        .filter(DialogPane.class::isInstance)
        .map(DialogPane.class::cast)
        .findFirst()
        .orElse(null);
  }
}
