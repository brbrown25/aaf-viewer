package com.bbrownsound.aafviewer.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bbrownsound.aafviewer.app.GraphLayout.Box;
import com.bbrownsound.aafviewer.app.TimelineLayout.Placed;
import com.bbrownsound.aafviewer.core.AafObject;
import com.bbrownsound.aafviewer.core.graph.ClassModel;
import com.bbrownsound.aafviewer.core.graph.Connections;
import com.bbrownsound.aafviewer.core.graph.Graph;
import com.bbrownsound.aafviewer.core.timeline.Block;
import com.bbrownsound.aafviewer.core.timeline.Track;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import javafx.application.ColorScheme;
import javafx.event.EventType;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.MenuBar;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextField;
import javafx.scene.control.TreeItem;
import javafx.scene.image.WritableImage;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.paint.Color;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Uses the real window, drawn in memory, the way a person would. */
class MainWindowTest {

  private Stage stage;
  private MainWindow window;

  @BeforeAll
  static void startToolkit() throws Exception {
    Fx.start();
  }

  @BeforeEach
  void openWindow() throws Exception {
    Fx.run(() -> {
      stage = new Stage();
      window = new MainWindow(stage, null);
      stage.show();
    });
  }

  @AfterEach
  void closeWindow() throws Exception {
    Fx.run(() -> {
      window.closeDocument();
      stage.close();
    });
  }

  @Test
  void opensTheSampleOnItsMainSequence() throws Exception {
    Fx.screenshot(stage, "welcome");
    Fx.run(() -> ((Button) find("#open-sample")).fire());
    Fx.waitFor(() -> stage.getTitle().startsWith("Sample project"));
    Fx.settle(stage);
    assertEquals("OTIO TEST - multitrack.Exported.01", text("#inspector-title"));
    assertTrue(text("#inspector-explanation").startsWith("A sequence"));
    assertFalse(find("#problems").isVisible());
    Fx.screenshot(stage, "timeline");
  }

  @Test
  void clickingSelectsAndExpandsABlock() throws Exception {
    openRealProject();
    Placed clip = placed(b -> b.kind() == Block.Kind.CLIP && b.label().equals("KOLL-HD.mp4"));
    click(clip, 22, 1);
    assertEquals(clip.block(), view().selected());
    assertEquals("KOLL-HD.mp4", text("#inspector-title"));
    double before = Fx.get(() -> view().currentLayout().height());

    click(clip, 5, 1);
    assertTrue(Fx.get(() -> view().currentLayout().height()) > before);
    Fx.screenshot(stage, "expanded-clip");
    Fx.run(() -> window.applyColors(ColorScheme.DARK));
    Fx.screenshot(stage, "dark");
    Placed tape = placed(b -> b.kind() == Block.Kind.SOURCE);
    assertTrue(tape.y() > clip.y());

    click(placed(b -> b == clip.block()), 60, 2);
    assertEquals(before, Fx.get(() -> view().currentLayout().height()));
  }

  @Test
  void expandingANarrowBlockZoomsInSoThatItCanBeRead() throws Exception {
    openRealProject();
    Placed effect = placed(b -> b.kind() == Block.Kind.EFFECT);
    Fx.run(() -> view().toggle(effect.block()));
    Placed clip = placed(b -> b.kind() == Block.Kind.CLIP && b.length() == 83);
    assertTrue(clip.width() < 20);
    Fx.run(() -> {
      view().select(clip);
      view().toggle(clip.block());
    });
    assertTrue(placed(b -> b == clip.block()).width() > 200);
    Fx.screenshot(stage, "expanded-effect");
  }

  @Test
  void onlyPictureAndSoundStartOpen() throws Exception {
    openRealProject();
    assertEquals(
        List.of("MARKER -", "PICTURE +", "SOUND +", "TIMECODE -", "OTHER -"),
        Fx.get(() ->
            view().currentLayout().rows().stream()
                .filter(r -> r.track() == null)
                .map(r -> r.group() + (r.folded() ? " -" : " +"))
                .toList()));
    chooseInList("KOLL-HD.mp4");
    assertTrue(Fx.get(() -> !view().currentLayout().blocks().isEmpty()));
  }

  @Test
  void aTrackFoldsIntoAStripAndBack() throws Exception {
    openRealProject();
    Placed clip = placed(b -> b.kind() == Block.Kind.CLIP && b.label().equals("KOLL-HD.mp4"));
    click(clip, 5, 1);
    double height = Fx.get(() -> view().currentLayout().height());
    clickRow(clip.track(), 24, 1);
    assertTrue(row(clip.track()).folded());
    assertNull(Fx.get(() -> view().currentLayout().find(clip.block())));
    assertTrue(
        Fx.get(() ->
            view().currentLayout().strips().stream().anyMatch(s -> s.block() == clip.block())));
    assertTrue(statusOf(0).endsWith("folded"), () -> statusOf(0));

    // The clip was open, and still is.
    clickRow(clip.track(), 300, 2);
    assertFalse(row(clip.track()).folded());
    assertEquals(height, Fx.get(() -> view().currentLayout().height()));

    clickRow(clip.track(), 60, 1);
    assertFalse(row(clip.track()).folded());
    assertEquals(clip.track().name(), text("#inspector-title"));
  }

  @Test
  void aGroupFoldsAllItsTracks() throws Exception {
    openRealProject();
    int before = Fx.get(() -> view().currentLayout().rows().size());
    clickRow(Track.Kind.SOUND, 60, 1);
    assertTrue(row(Track.Kind.SOUND).folded());
    assertEquals(before - 3, Fx.get(() -> view().currentLayout().rows().size()));
    clickRow(Track.Kind.MARKER, 60, 1);
    assertEquals(
        3,
        Fx.get(() ->
            view().currentLayout().blocks().stream()
                .filter(p -> p.block().kind() == Block.Kind.MARKER)
                .count()));

    // Going to another mob and back keeps what was folded.
    chooseInList("KOLL-HD.mp4");
    chooseInList("OTIO TEST - multitrack.Exported.01");
    assertTrue(row(Track.Kind.SOUND).folded());
    assertFalse(row(Track.Kind.MARKER).folded());
  }

  @Test
  void theButtonFoldsTheTracksThatAreListed() throws Exception {
    openRealProject();
    Fx.run(() -> button("Collapse tracks").fire());
    assertTrue(Fx.get(() -> view().currentLayout().blocks().isEmpty()));
    Fx.screenshot(stage, "collapsed-tracks");
    clickRow(Track.Kind.TIMECODE, 10, 1);
    assertFalse(Fx.get(() -> view().currentLayout().blocks().isEmpty()));
    clickRow(Track.Kind.TIMECODE, 10, 1);
    Fx.run(() -> button("Expand tracks").fire());
    assertFalse(Fx.get(() -> view().currentLayout().blocks().isEmpty()));
    clickRow(Track.Kind.PICTURE, 10, 1);
    clickRow(Track.Kind.SOUND, 10, 1);
    assertTrue(Fx.get(() -> button("Collapse tracks").isDisabled()));
  }

  @Test
  void selectingSomethingElsewhereOpensItsTrack() throws Exception {
    openRealProject();
    Placed clip = placed(b -> b.kind() == Block.Kind.CLIP && b.label().equals("KOLL-HD.mp4"));
    clickRow(clip.track(), 24, 1);
    clickRow(Track.Kind.PICTURE, 10, 1);
    Fx.run(() -> view().highlight(clip.track().slot()));
    assertFalse(row(Track.Kind.PICTURE).folded());
    assertTrue(row(clip.track()).folded());

    clickRow(Track.Kind.PICTURE, 10, 1);
    Fx.run(() -> view().highlight(clip.block().object()));
    assertFalse(row(Track.Kind.PICTURE).folded());
    assertFalse(row(clip.track()).folded());
  }

  @Test
  void theKeyboardFoldsTracks() throws Exception {
    openRealProject();
    Placed clip = placed(b -> b.kind() == Block.Kind.CLIP);
    Fx.run(() -> view().select(clip));
    pressShift(KeyCode.LEFT);
    assertTrue(row(clip.track()).folded());
    pressShift(KeyCode.LEFT);
    assertTrue(row(Track.Kind.PICTURE).folded());
    pressShift(KeyCode.RIGHT);
    assertFalse(row(Track.Kind.PICTURE).folded());
    pressShift(KeyCode.DOWN);
    assertEquals(clip.track().name(), text("#inspector-title"));
    pressShift(KeyCode.RIGHT);
    assertFalse(row(clip.track()).folded());
    pressShift(KeyCode.UP);
    pressShift(KeyCode.UP);
    pressShift(KeyCode.RIGHT);
    assertFalse(row(Track.Kind.MARKER).folded());
  }

  private TimelineLayout.Row row(Object key) throws Exception {
    return Fx.get(() ->
        view().currentLayout().rows().stream()
            .filter(r -> r.key() == key)
            .findFirst()
            .orElseThrow());
  }

  /** Clicks a row of the timeline, which has to be in view without scrolling. */
  private void clickRow(Object key, double x, int count) throws Exception {
    double y = row(key).y() + 11 + 28;
    Fx.run(() -> {
      Node canvas = view().lookup("#timeline-canvas");
      canvas.fireEvent(mouse(MouseEvent.MOUSE_MOVED, canvas.localToScene(x, y), 0));
      canvas.fireEvent(mouse(MouseEvent.MOUSE_PRESSED, canvas.localToScene(x, y), count));
    });
  }

  private void pressShift(KeyCode code) throws Exception {
    Fx.run(() ->
        view()
            .lookup("#timeline-canvas")
            .fireEvent(
                new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, true, false, false, false)));
  }

  @Test
  void theKeyboardMovesAndExpands() throws Exception {
    openRealProject();
    press(KeyCode.DOWN);
    Block first = view().selected();
    press(KeyCode.DOWN);
    press(KeyCode.DOWN);
    Block below = view().selected();
    assertNotEquals(first, below);
    press(KeyCode.RIGHT);
    Block right = view().selected();
    assertTrue(right == below || right.start() >= below.start());
    press(KeyCode.UP);
    press(KeyCode.LEFT);
    press(KeyCode.PLUS);
    press(KeyCode.MINUS);
    double before = Fx.get(() -> view().currentLayout().height());
    Fx.run(() -> view().select(firstPlaced(b -> b.kind() == Block.Kind.CLIP)));
    press(KeyCode.ENTER);
    assertTrue(Fx.get(() -> view().currentLayout().height()) > before);
  }

  @Test
  void aClipLeadsToItsSource() throws Exception {
    openRealProject();
    click(placed(b -> b.kind() == Block.Kind.CLIP && b.label().equals("KOLL-HD.mp4")), 22, 1);
    Fx.run(() -> ((Button) find("#inspector-open")).fire());
    assertEquals("Master clip · AAF class MasterMob", text("#inspector-type"));
    assertTrue(placed(b -> b.kind() == Block.Kind.CLIP).width() > 300);
  }

  @Test
  void theSelectionFollowsToTheMetadata() throws Exception {
    openRealProject();
    Placed clip = placed(b -> b.kind() == Block.Kind.CLIP);
    Fx.run(() -> {
      view().select(clip);
      tabs().getSelectionModel().select(2);
    });
    assertEquals(clip.block().object(), Fx.get(() -> metadata().selected().object()));
    Fx.screenshot(stage, "metadata");
  }

  @Test
  void connectionsLeadFromTheSequenceToTheFiles() throws Exception {
    openRealProject();
    showDiagram(1, connections());
    Fx.screenshot(stage, "connections");
    GraphLayout before = connections().currentLayout();
    Box sequence = before.boxes().getFirst();
    assertEquals(Graph.Kind.SEQUENCE, sequence.node().kind());

    clickBox(connections(), sequence, 14, 1);
    GraphLayout open = nextLayout(connections(), before);
    assertTrue(open.boxes().size() > before.boxes().size());
    Fx.screenshot(stage, "connections-open");

    Fx.run(() -> button("Open all").fire());
    GraphLayout all = nextLayout(connections(), open);
    assertTrue(all.boxes().size() > open.boxes().size() + 20);
    Fx.run(() -> connections().fit());
    Fx.screenshot(stage, "connections-all");

    Fx.run(() -> button("Close all").fire());
    GraphLayout closed = nextLayout(connections(), all);
    Box clip = box(closed, "KOLL-HD.mp4");
    clickBox(connections(), clip, 60, 1);
    assertEquals("KOLL-HD.mp4", text("#inspector-title"));
    Fx.screenshot(stage, "connections-selected");
    Fx.run(() -> ((CheckBox) find("#connections-definitions")).fire());
    nextLayout(connections(), closed);
    Fx.run(() -> window.applyColors(ColorScheme.DARK));
    Fx.screenshot(stage, "connections-dark");
  }

  @Test
  void theSelectionFollowsToTheConnections() throws Exception {
    openRealProject();
    Placed clip = placed(b -> b.kind() == Block.Kind.CLIP && b.label().equals("KOLL-HD.mp4"));
    click(clip, 22, 1);
    showDiagram(1, connections());
    // The clip is inside the sequence, which is closed.
    Fx.run(() -> window.fit());
    Fx.run(() -> ((Button) find("#inspector-open")).fire());
    assertEquals("Master clip · AAF class MasterMob", text("#inspector-type"));
    assertEquals(1, tabs().getSelectionModel().getSelectedIndex());
    assertEquals(
        Graph.Kind.CLIP,
        Fx.get(() -> connections().currentLayout().find(connections().selected()).node().kind()));
  }

  @Test
  void theDiagramMarksWhatWasSelectedOnTheTimeline() throws Exception {
    openRealProject();
    Placed clip = placed(b -> b.kind() == Block.Kind.CLIP);
    Fx.run(() -> view().select(clip));
    showDiagram(1, connections());
    AafObject sequence = Fx.get(() -> (AafObject) shownBoxes(connections()).getFirst().key());
    // The clip is inside the sequence, which is closed.
    assertEquals(sequence, Fx.get(() -> connections().selected()));

    GraphLayout closed = connections().currentLayout();
    Fx.run(() -> button("Open all").fire());
    nextLayout(connections(), closed);
    Fx.run(() -> tabs().getSelectionModel().select(0));
    Fx.run(() -> view().select(clip));
    Fx.run(() -> tabs().getSelectionModel().select(1));
    assertEquals(clip.block().object(), Fx.get(() -> connections().selected()));

    GraphLayout open = connections().currentLayout();
    Fx.run(() -> button("Close all").fire());
    nextLayout(connections(), open);
    assertEquals(sequence, Fx.get(() -> connections().selected()));
  }

  @Test
  void theListLeadsToAMobInTheOpenView() throws Exception {
    openRealProject();
    showDiagram(1, connections());
    GraphLayout sequence = connections().currentLayout();
    AafObject clip = chooseInList("KOLL-HD.mp4");
    GraphLayout around = nextLayout(connections(), sequence);
    assertEquals(1, tabs().getSelectionModel().getSelectedIndex());
    assertEquals(clip, around.boxes().getFirst().node().key());
    assertEquals(clip, Fx.get(() -> connections().selected()));

    Fx.run(() -> ((CheckBox) find("#connections-whole")).fire());
    GraphLayout whole = nextLayout(connections(), around);
    assertTrue(whole.boxes().size() > around.boxes().size());
    assertEquals(clip, Fx.get(() -> connections().selected()));

    Fx.run(() -> tabs().getSelectionModel().select(2));
    chooseInList("out-b (loop)-HD.mp4");
    assertEquals(0, tabs().getSelectionModel().getSelectedIndex());
    assertEquals("out-b (loop)-HD.mp4", text("#inspector-title"));
  }

  @Test
  void theMenuActsOnTheOpenView() throws Exception {
    openRealProject();
    double fitted = Fx.get(() -> placedWidth());
    choose("Zoom In");
    assertTrue(Fx.get(() -> placedWidth()) > fitted);
    choose("Fit");
    assertEquals(fitted, Fx.get(() -> placedWidth()), 0.01);

    choose("Connections");
    nextLayout(connections(), null);
    checkZoom(connections());
    choose("Class Model");
    nextLayout(classes(), null);
    checkZoom(classes());
    choose("Metadata");
    assertEquals(2, tabs().getSelectionModel().getSelectedIndex());
    choose("Timeline");
    assertEquals(0, tabs().getSelectionModel().getSelectedIndex());
  }

  @Test
  void theZoomKeysWorkWithoutTheMenu() throws Exception {
    openRealProject();
    double fitted = Fx.get(() -> placedWidth());
    for (KeyCode[] pair :
        new KeyCode[][] {{KeyCode.EQUALS, KeyCode.MINUS}, {KeyCode.ADD, KeyCode.SUBTRACT}}) {
      pressShortcut(pair[0], pair[0] == KeyCode.EQUALS);
      assertEquals(fitted * 1.5, Fx.get(() -> placedWidth()), 0.01);
      pressShortcut(pair[1], false);
      assertEquals(fitted, Fx.get(() -> placedWidth()), 0.01);
    }
  }

  /** Presses a key with Command on a Mac, and with Control elsewhere. */
  private void pressShortcut(KeyCode code, boolean shift) throws Exception {
    boolean mac = System.getProperty("os.name").startsWith("Mac");
    Fx.run(() ->
        view()
            .lookup("#timeline-canvas")
            .fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, shift, !mac, false, mac)));
  }

  @Test
  void aSourceThatIsNotInTheFileIsExplained() throws Exception {
    openRealProject();
    showDiagram(1, connections());
    GraphLayout before = connections().currentLayout();
    Fx.run(() -> connections().show(GraphViewTest.oneOf(Graph.Kind.MISSING), null));
    GraphLayout missing = nextLayout(connections(), before);
    clickBox(connections(), missing.boxes().getFirst(), 30, 1);
    assertTrue(Fx.get(() -> statusOf(1)).contains("not saved with it"), () -> statusOf(1));
  }

  @Test
  void openAllNeedsASelection() throws Exception {
    openRealProject();
    showDiagram(1, connections());
    Fx.run(() -> connections().highlight(null));
    Fx.run(() -> button("Open all").fire());
    assertEquals("Select a box first.", Fx.get(() -> statusOf(1)));
  }

  @Test
  void theNeighbourhoodOfAClassFollowsTheSelection() throws Exception {
    openRealProject();
    showDiagram(3, classes());
    GraphLayout used = classes().currentLayout();
    clickBox(classes(), box(used, "MobSlot"), 30, 2);
    GraphLayout slot = nextLayout(classes(), used);
    clickBox(classes(), box(slot, "Segment"), 30, 2);
    GraphLayout segment = nextLayout(classes(), slot);
    assertTrue(segment.boxes().stream().anyMatch(b -> b.node().title().equals("Filler")));

    Fx.run(() -> tabs().getSelectionModel().select(0));
    Placed clip = placed(b -> b.kind() == Block.Kind.CLIP);
    Fx.run(() -> view().select(clip));
    Fx.run(() -> tabs().getSelectionModel().select(3));
    GraphLayout around = nextLayout(classes(), segment);
    Box marked = Fx.get(() -> around.find(classes().selected()));
    assertEquals(clip.block().object().className(), marked.node().title());
  }

  @Test
  void theKeyboardMovesThroughADiagram() throws Exception {
    openRealProject();
    showDiagram(1, connections());
    Fx.run(() -> connections().highlight(null));
    pressIn(connections(), KeyCode.RIGHT);
    Object first = connections().selected();
    pressIn(connections(), KeyCode.RIGHT);
    Object second = connections().selected();
    assertNotEquals(first, second);
    pressIn(connections(), KeyCode.PLUS);
    pressIn(connections(), KeyCode.MINUS);
    pressIn(connections(), KeyCode.LEFT);
    GraphLayout before = connections().currentLayout();
    pressIn(connections(), KeyCode.ENTER);
    assertNotEquals(before, nextLayout(connections(), before));
  }

  @Test
  void theClassModelExplainsAClass() throws Exception {
    openRealProject();
    showDiagram(3, classes());
    Fx.screenshot(stage, "classes");
    GraphLayout used = classes().currentLayout();
    clickBox(classes(), box(used, "SourceClip"), 30, 1);
    assertEquals("SourceClip", text("#inspector-title"));
    assertTrue(text("#inspector-explanation").startsWith("A reference to part of another mob"));

    clickBox(classes(), box(used, "MobSlot"), 30, 2);
    GraphLayout around = nextLayout(classes(), used);
    assertTrue(around.boxes().size() < used.boxes().size());
    Fx.screenshot(stage, "classes-around");

    Fx.run(() -> {
      @SuppressWarnings("unchecked")
      ComboBox<ClassModel.Scope> scope = (ComboBox<ClassModel.Scope>) find("#classes-scope");
      scope.setValue(ClassModel.Scope.ALL);
    });
    GraphLayout all = nextLayout(classes(), around);
    assertTrue(all.boxes().size() > used.boxes().size());
    Fx.run(() -> ((CheckBox) find("#classes-properties")).fire());
    GraphLayout detailed = nextLayout(classes(), all);
    Fx.run(() -> ((CheckBox) find("#classes-references")).fire());
    nextLayout(classes(), detailed);
    Fx.run(() -> window.fit());
    Fx.screenshot(stage, "classes-all");
  }

  @Test
  void everySampleCanBeArrangedWithEverythingOpen() throws Exception {
    for (Path sample : Samples.healthy()) {
      try (Document document = Document.open(sample, "sample")) {
        Set<AafObject> open = new HashSet<>();
        document.mobs().mobs().forEach(m -> open.addAll(Connections.withContents(m)));
        Graph graph = document.connections().from(null, open, true);
        long before = System.nanoTime();
        GraphLayout layout = GraphLayout.of(graph, n -> 150);
        assertEquals(graph.allNodes().count(), layout.boxes().size());
        assertEquals(graph.edges().size(), layout.lines().size(), sample::toString);
        assertTrue(System.nanoTime() - before < 20_000_000_000L, sample::toString);
        System.out.printf(
            "%s: %d boxes, %d ms%n",
            sample.getFileName(), layout.boxes().size(), (System.nanoTime() - before) / 1_000_000);
      }
    }
  }

  @Test
  void searchStepsThroughMatches() throws Exception {
    openRealProject();
    Fx.run(() -> {
      tabs().getSelectionModel().select(2);
      ((TextField) metadata().lookup("#metadata-search")).setText("locator");
      metadata().findNext();
    });
    Rows.Row first = Fx.get(() -> metadata().selected());
    assertTrue(first.name().toLowerCase(Locale.ROOT).contains("locator"), first::name);
    Fx.run(() -> metadata().findNext());
    Rows.Row second = Fx.get(() -> metadata().selected());
    assertNotEquals(first, second);
    assertTrue(second.name().toLowerCase(Locale.ROOT).contains("locator"), second::name);
  }

  @Test
  void everyMobOfEverySampleCanBeDrawn() throws Exception {
    for (Path sample : Samples.healthy()) {
      try (Document document = Document.open(sample, "sample")) {
        for (var mob : document.mobs().mobs()) {
          Fx.run(() -> {
            TimelineView view = new TimelineView(o -> {});
            view.resize(900, 500);
            view.layout();
            view.show(document.timeline(mob));
            for (Placed p : List.copyOf(view.currentLayout().blocks())) {
              view.toggle(p.block());
            }
            view.foldOrUnfoldAll();
            assertTrue(view.currentLayout().height() >= 0);
          });
        }
      }
    }
  }

  @Test
  void messagesHaveTheColorsOfTheWindow() throws Exception {
    for (ColorScheme scheme : ColorScheme.values()) {
      Fx.run(() -> window.applyColors(scheme));
      choose("About AAF Viewer");
      Fx.run(() -> {
        DialogPane pane =
            Stage.getWindows().stream()
                .map(w -> w.getScene().getRoot())
                .filter(DialogPane.class::isInstance)
                .map(DialogPane.class::cast)
                .findFirst()
                .orElseThrow();
        WritableImage image = pane.getScene().snapshot(null);
        double corner =
            image.getPixelReader().getColor(4, (int) image.getHeight() - 4).getBrightness();
        assertEquals(scheme == ColorScheme.DARK, corner < 0.3, scheme + " " + corner);
        assertEquals(scheme == ColorScheme.DARK, brightnessOfText(pane) > 0.7, scheme::toString);
        pane.getScene().getWindow().hide();
      });
    }
  }

  @Test
  void listsTheShortcutsInOneWindow() throws Exception {
    choose("Keyboard Shortcuts");
    choose("Keyboard Shortcuts");
    List<Stage> open =
        Fx.get(() ->
            Stage.getWindows().stream()
                .map(Stage.class::cast)
                .filter(s -> "Keyboard Shortcuts".equals(s.getTitle()))
                .toList());
    assertEquals(1, open.size());
    Fx.screenshot(open.getFirst(), "shortcuts");
    Fx.run(() -> {
      Set<String> shown =
          open.getFirst().getScene().getRoot().lookupAll("#shortcuts .label").stream()
              .map(n -> ((Label) n).getText())
              .collect(Collectors.toSet());
      assertTrue(shown.containsAll(List.of("P", "Play or stop the selected clip", "Quit")));
      ((MenuBar) stage.getScene().getRoot().lookup(".menu-bar"))
          .getMenus().stream()
              .flatMap(m -> m.getItems().stream())
              .filter(i -> i.getAccelerator() != null)
              .forEach(i ->
                  assertTrue(shown.contains(i.getAccelerator().getDisplayText()), i.getText()));
      open.getFirst().hide();
    });
    choose("Keyboard Shortcuts");
    Fx.run(() ->
        Stage.getWindows().stream()
            .filter(w -> w != stage)
            .toList()
            .forEach(javafx.stage.Window::hide));
  }

  private static double brightnessOfText(DialogPane pane) {
    return ((Color) ((Label) pane.lookup(".content.label")).getTextFill()).getBrightness();
  }

  @Test
  void aFileThatIsNotAnAafGivesAMessage(@TempDir Path folder) throws Exception {
    Path wrong = Files.writeString(folder.resolve("notes.aaf"), "not an AAF");
    Fx.run(() -> window.open(wrong));
    Label message =
        Fx.waitForValue(() ->
            Stage.getWindows().stream()
                .map(w -> w.getScene().getRoot().lookup(".dialog-pane .content.label"))
                .filter(Label.class::isInstance)
                .map(Label.class::cast)
                .findFirst()
                .orElse(null));
    assertTrue(message.getText().contains("notes.aaf is not an AAF file"), message.getText());
    assertInstanceOf(Button.class, find("#open-sample"));
    Fx.run(() -> message.getScene().getWindow().hide());
  }

  @Test
  void closingReturnsToTheStart() throws Exception {
    openRealProject();
    Fx.run(() -> window.closeDocument());
    assertInstanceOf(Button.class, find("#open-sample"));
    assertNull(find("#timeline-canvas"));
  }

  private void openRealProject() throws Exception {
    Fx.run(() -> window.open(Samples.MULTITRACK));
    Fx.waitFor(() -> stage.getTitle().startsWith("multitrack"));
    Fx.settle(stage);
  }

  private Node find(String id) throws Exception {
    return Fx.get(() -> stage.getScene().lookup(id));
  }

  private String text(String id) throws Exception {
    return ((Label) find(id)).getText();
  }

  private TabPane tabs() {
    return (TabPane) stage.getScene().lookup(".tab-pane");
  }

  private TimelineView view() {
    return (TimelineView) tabs().getTabs().get(0).getContent();
  }

  private MetadataView metadata() {
    return (MetadataView) tabs().getTabs().get(2).getContent();
  }

  private static List<Graph.Node> shownBoxes(GraphView diagram) {
    return diagram.currentLayout().boxes().stream().map(Box::node).toList();
  }

  private String statusOf(int tab) {
    return ((Label) ((BorderPane) tabs().getTabs().get(tab).getContent()).getBottom()).getText();
  }

  /** How wide the first clip of the timeline is on the screen. */
  private double placedWidth() {
    return firstPlaced(b -> b.kind() == Block.Kind.CLIP).width();
  }

  private void checkZoom(GraphView diagram) throws Exception {
    choose("Fit");
    double fitted = Fx.get(() -> scale(diagram));
    choose("Zoom In");
    double nearer = Fx.get(() -> scale(diagram));
    assertTrue(nearer > fitted);
    choose("Zoom Out");
    assertEquals(fitted, Fx.get(() -> scale(diagram)), 0.001);
  }

  static double scale(GraphView diagram) {
    return diagram.onCanvas(1, 0).getX() - diagram.onCanvas(0, 0).getX();
  }

  /** Chooses an item of the menu bar. */
  private void choose(String name) throws Exception {
    Fx.run(() ->
        ((MenuBar) stage.getScene().getRoot().lookup(".menu-bar"))
            .getMenus().stream()
                .flatMap(m -> m.getItems().stream())
                .filter(i -> name.equals(i.getText()))
                .findFirst()
                .orElseThrow()
                .fire());
  }

  /** Selects a mob in the list on the left, as a click does. */
  private AafObject chooseInList(String name) throws Exception {
    return Fx.get(() -> {
      MobList list = (MobList) stage.getScene().getRoot().lookup(".tree-view");
      for (TreeItem<Object> group : list.getRoot().getChildren()) {
        for (TreeItem<Object> item : group.getChildren()) {
          if (item.getValue() instanceof AafObject mob && name.equals(Display.mob(mob))) {
            list.getSelectionModel().select(item);
            return mob;
          }
        }
      }
      throw new AssertionError(name);
    });
  }

  private GraphView connections() {
    return ((ConnectionsView) tabs().getTabs().get(1).getContent()).graph();
  }

  private GraphView classes() {
    return ((ClassModelView) tabs().getTabs().get(3).getContent()).graph();
  }

  private void showDiagram(int tab, GraphView diagram) throws Exception {
    Fx.run(() -> tabs().getSelectionModel().select(tab));
    Fx.settle(stage);
    nextLayout(diagram, null);
  }

  /** Waits until a diagram has been arranged again. */
  private static GraphLayout nextLayout(GraphView diagram, GraphLayout before) throws Exception {
    return Fx.waitForValue(() -> {
      GraphLayout layout = diagram.currentLayout();
      return layout == before ? null : layout;
    });
  }

  private static Box box(GraphLayout layout, String title) {
    return layout.boxes().stream()
        .filter(b -> b.node().title().equals(title))
        .findFirst()
        .orElseThrow();
  }

  private Button button(String text) {
    return stage.getScene().getRoot().lookupAll(".button").stream()
        .filter(Button.class::isInstance)
        .map(Button.class::cast)
        .filter(b -> b.getText().equals(text))
        .findFirst()
        .orElseThrow();
  }

  private void clickBox(GraphView diagram, Box box, double inBox, int count) throws Exception {
    Fx.run(() -> {
      Point2D at = diagram.onCanvas(box.area().getMinX() + inBox, box.area().getMinY() + 16);
      Point2D point = diagram.canvas().localToScene(at);
      diagram.canvas().fireEvent(mouse(MouseEvent.MOUSE_PRESSED, point, count));
      diagram.canvas().fireEvent(mouse(MouseEvent.MOUSE_CLICKED, point, count));
    });
  }

  private static MouseEvent mouse(EventType<MouseEvent> type, Point2D at, int count) {
    double x = at.getX();
    double y = at.getY();
    return new MouseEvent(
        type,
        x,
        y,
        x,
        y,
        MouseButton.PRIMARY,
        count,
        false,
        false,
        false,
        false,
        true,
        false,
        false,
        true,
        false,
        true,
        null);
  }

  private static void pressIn(GraphView diagram, KeyCode code) throws Exception {
    Fx.run(() ->
        diagram
            .canvas()
            .fireEvent(
                new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, false, false, false)));
  }

  private Placed firstPlaced(Predicate<Block> wanted) {
    return view().currentLayout().blocks().stream()
        .filter(p -> wanted.test(p.block()))
        .findFirst()
        .orElseThrow();
  }

  private Placed placed(Predicate<Block> wanted) throws Exception {
    return Fx.get(() -> firstPlaced(wanted));
  }

  private void click(Placed placed, double inBar, int count) throws Exception {
    Fx.run(() -> {
      Node canvas = view().lookup("#timeline-canvas");
      double[] at = view().onCanvas(placed);
      Point2D point = canvas.localToScene(at[0] + inBar, at[1] + 10);
      canvas.fireEvent(mouse(MouseEvent.MOUSE_PRESSED, point, count));
    });
  }

  private void press(KeyCode code) throws Exception {
    Fx.run(() ->
        view()
            .lookup("#timeline-canvas")
            .fireEvent(
                new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, false, false, false)));
  }
}
