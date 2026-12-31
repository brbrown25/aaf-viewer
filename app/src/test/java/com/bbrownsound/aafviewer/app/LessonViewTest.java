package com.bbrownsound.aafviewer.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bbrownsound.aafviewer.app.Lesson.Condition;
import com.bbrownsound.aafviewer.app.Lesson.Kind;
import com.bbrownsound.aafviewer.app.TimelineLayout.Placed;
import com.bbrownsound.aafviewer.core.AafObject;
import com.bbrownsound.aafviewer.core.check.Finding;
import com.bbrownsound.aafviewer.core.timeline.MobInfo;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Predicate;
import javafx.application.ColorScheme;
import javafx.application.Platform;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuBar;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TabPane;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeTableView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Takes lessons in the real window, drawn in memory. */
class LessonViewTest {

  private static final String CLIP = "KOLL-HD.mp4";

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
  void findsTheRecordingBehindAClip() throws Exception {
    startFromMenu("Find the recording behind a clip");
    assertEquals("Step 1 of 5", text("#lesson-place"));
    assertFalse(isDone());
    clickBlock(clip(), 30);
    finish("This is a source clip.");
    clickBlock(clip(), 6);
    finish("Each row below the clip");
    fire("#lesson-help");
    clickBlock(
        p ->
            p.block().kind().name().equals("SOURCE")
                && hasRole(p.block().object(), "Imported from"),
        30);
    Fx.waitFor(this::isDone);
    Fx.screenshot(stage, "lesson");
    Fx.run(() -> window.applyColors(ColorScheme.DARK));
    Fx.screenshot(stage, "lesson-dark");
    finish("The trail ends here");
    answer("A tape");
    assertEquals("Not “A tape”. Try again, or ask for a hint.", text("#lesson-result"));
    assertFalse(isDone());
    answer("An imported file");
    finish("For something shot on tape");
    showTab(1);
    finish("The sequence is on the left");
    assertEquals("Finished", text("#lesson-place"));
    assertEquals("That was the last step, and you did them all.", text("#lesson-step"));
    fire("#lesson-next");
    assertFalse(Fx.get(() -> find("#lesson").isVisible()));
  }

  @Test
  void tellsTheEditFromTheMedia() throws Exception {
    startFromMenu("The edit and the media");
    clickBlock(clip(), 30);
    finish("A start, a length");
    answer("Nearly 27 seconds");
    finish("It is 26.67 seconds");
    assertTrue(Fx.get(() -> find("#inspector-open").isVisible()));
    fire("#inspector-open");
    finish("This is the master clip");
    chooseInList("KOLL-HD.mp4.PHYS – KOLL-HD.mp4.V159BAB2C9.mxf");
    finish("This stands for the picture file");
    showTab(2);
    chooseBelowSelection("EssenceDescription", "CDCIDescriptor");
    finish("Its properties say");
    answer("In a separate file");
    finish("The locator gives the place");
    assertEquals("Finished", text("#lesson-place"));
  }

  @Test
  void findsWhatWouldBeMissing() throws Exception {
    startFromMenu("Would this arrive complete?");
    showTab(4);
    finish("The checks found nothing wrong");
    chooseFinding("Media that is not included", false);
    finish("The picture and sound are in 15 other files");
    answer("Three");
    finish("There is one file for the picture");
    // One of the places in a finding counts as well.
    chooseFinding("Clips with handles shorter than 1 second", true);
    finish("A handle is spare material");
    answer("The edit without picture and sound");
    finish("Every cut, name and timecode is there");
    assertEquals("Finished", text("#lesson-place"));
  }

  @Test
  void theExampleInTheDocumentationWorks(@TempDir Path folder) throws Exception {
    Path file = folder.resolve("example.txt");
    Files.writeString(file, LessonReaderTest.example());
    Fx.run(() -> window.openLesson(file));
    waitForSample();
    // On the arrow.
    clickBlock(p -> p.block().label().equals("Audio Pan"), 5);
    finish("Below the effect are the sound clips");
    clickBlock(p -> p.block().label().equals("Audio Pan"), 30);
    finish("AAF calls an effect");
    answer("Where the sound comes from");
    finish("It places the sound");
    // Nothing to do here, only to read.
    assertTrue(isDone());
    assertFalse(Fx.get(() -> find("#lesson-result").isVisible()));
    fire("#lesson-next");
    assertEquals("Finished", text("#lesson-place"));
  }

  @Test
  void goesOnAndBackWithoutLosingWhatIsDone() throws Exception {
    startFromMenu("Find the recording behind a clip");
    assertTrue(Fx.get(() -> find("#lesson-back").isDisabled()));
    fire("#lesson-help");
    assertTrue(text("#lesson-hint").startsWith("Hint: Picture clips are blue."));
    assertEquals("Skip", nextText());
    fire("#lesson-next");
    assertEquals("Step 2 of 5", text("#lesson-place"));
    assertFalse(Fx.get(() -> find("#lesson-hint").isVisible()));
    fire("#lesson-back");
    clickBlock(clip(), 30);
    finish("This is a source clip.");
    fire("#lesson-back");
    assertEquals("Next", nextText());
    assertTrue(text("#lesson-result").startsWith("✓ Done. This is a source clip."));
    for (int i = 0; i < 5; i++) {
      fire("#lesson-next");
    }
    assertEquals(
        "That was the last step. You did 1 of 5. Go back to try the others.", text("#lesson-step"));
    fire("#lesson-back");
    assertEquals("Step 5 of 5", text("#lesson-place"));
    fire("#lesson-end");
    assertFalse(Fx.get(() -> find("#lesson").isVisible()));
  }

  /** What gets the focus is what a screen reader reads. */
  @Test
  void worksWithTheKeyboardAndSaysWhatHappens() throws Exception {
    startFromMenu("Find the recording behind a clip");
    assertEquals("lesson-step", focused().getId());
    assertTrue(focused().getAccessibleText().startsWith("Step 1 of 5. Click the clip"));
    clickBlock(clip(), 30);
    Fx.waitFor(this::isDone);
    assertEquals("lesson-next", focused().getId());
    assertTrue(focused().getAccessibleText().startsWith("✓ Done. This is a source clip."));
    assertTrue(focused().getAccessibleText().endsWith("Next step"));
    press(focused(), KeyCode.SPACE);
    assertEquals("Step 2 of 5", text("#lesson-place"));
    Node canvas = Fx.get(() -> find("#timeline-canvas"));
    Fx.run(canvas::requestFocus);
    press(canvas, KeyCode.ENTER);
    finish("Each row below the clip");
    fire("#lesson-next");
    answer("A film roll");
    assertEquals("lesson-result", focused().getId());
    fire("#lesson-help");
    assertEquals("lesson-hint", focused().getId());
  }

  @Test
  void whatWasChosenBeforeALessonDoesNotCount() throws Exception {
    Fx.run(window::openSample);
    waitForSample();
    clickBlock(clip(), 30);
    startFromMenu("Find the recording behind a clip");
    settleSteps();
    assertFalse(isDone());
  }

  @Test
  void aLessonAboutTheSampleEndsWithIt() throws Exception {
    startFromMenu("Would this arrive complete?");
    Fx.run(() -> window.open(Samples.MULTITRACK));
    Fx.waitFor(() -> stage.getTitle().startsWith("multitrack"));
    assertFalse(Fx.get(() -> find("#lesson").isVisible()));
  }

  /** A lesson about a teacher's own file stays while the student opens that file. */
  @Test
  void aLessonCanWaitForAnotherFile(@TempDir Path folder) throws Exception {
    Path file = folder.resolve("own.txt");
    Files.writeString(
        file,
        "title=T\ngoal=G\nstep.1=S\nstep.1.done=select: Sequence\n"
            + "step.2=S\nstep.2.done=open: Sound\n");
    Fx.run(() -> window.openLesson(file));
    settleSteps();
    assertFalse(isDone());
    Fx.run(() -> window.open(Samples.MULTITRACK));
    Fx.waitFor(() -> stage.getTitle().startsWith("multitrack"));
    chooseInList("OTIO TEST - multitrack.Exported.01");
    finish("✓ Done.");
    finish("✓ Done.");
    Fx.run(window::closeDocument);
    assertFalse(Fx.get(() -> find("#lesson").isVisible()));
  }

  @Test
  void aBrokenLessonSaysWhatIsWrong(@TempDir Path folder) throws Exception {
    Path file = folder.resolve("broken.txt");
    Files.writeString(file, "title=T\ngoal=G\nstep.1=S\nstep.1.done=jump: high\n");
    // The message waits for an answer, so nothing may wait for it here.
    Platform.runLater(() -> window.openLesson(file));
    Stage message =
        Fx.waitForValue(() ->
            Window.getWindows().stream()
                .filter(w -> w != stage && w.isShowing() && w instanceof Stage)
                .map(Stage.class::cast)
                .findFirst()
                .orElse(null));
    String said =
        Fx.get(() ->
            message.getScene().getRoot().lookupAll(".label").stream()
                .filter(Label.class::isInstance)
                .map(l -> ((Label) l).getText())
                .toList()
                .toString());
    Fx.run(message::close);
    assertTrue(said.contains("Could not open the lesson broken.txt"), said);
    assertTrue(said.contains("Line 4, step.1.done: \"jump\" is not known."), said);
    assertFalse(Fx.get(() -> find("#lesson").isVisible()));
  }

  @Test
  void theFirstScreenOffersTheLessons() throws Exception {
    Fx.settle(stage);
    MenuButton lessons = (MenuButton) Fx.get(() -> find("#start-lesson"));
    assertEquals("Open Lesson File…", lessons.getItems().getLast().getText());
    Fx.run(() -> lessons.getItems().getFirst().fire());
    waitForSample();
    assertEquals("Find the recording behind a clip", text("#lesson-title"));
  }

  @Test
  void nothingIsMetWithoutAFile() throws Exception {
    LessonState empty = new LessonState(null, "Check", null, null, "");
    assertFalse(empty.meets(new Condition(Kind.TAB, "Check", "")));
    startFromMenu("Would this arrive complete?");
    Document document;
    try (Document opened = Document.open(Samples.MULTITRACK, "x")) {
      document = opened;
      LessonState state = new LessonState(document, "Check", null, null, "Effects are used");
      assertTrue(state.meets(new Condition(Kind.TAB, "check", "")));
      assertFalse(state.meets(new Condition(Kind.TAB, "Timeline", "")));
      assertTrue(state.meets(new Condition(Kind.FINDING, "effects are used", "")));
      assertFalse(state.meets(new Condition(Kind.FINDING, "Other", "")));
      assertFalse(state.meets(new Condition(Kind.SELECT, "Mob", "")));
      assertFalse(state.meets(new Condition(Kind.OPEN, "A1", "")));
      assertFalse(state.meets(new Condition(Kind.ANSWER, "A", "")));
      AafObject sequence = document.main().orElseThrow();
      LessonState chosen = new LessonState(document, "Check", sequence, null, "");
      assertTrue(chosen.meets(new Condition(Kind.SELECT, "Mob", "")));
      assertTrue(chosen.meets(new Condition(Kind.SELECT, "sequence", "")));
      assertFalse(chosen.meets(new Condition(Kind.SELECT, "Sequence", "Other")));
      assertFalse(chosen.meets(new Condition(Kind.SELECT, "Tape", "")));
    }
  }

  // Helpers

  private static boolean hasRole(AafObject mob, String role) {
    return MobInfo.role(mob).equals(role);
  }

  private static Predicate<Placed> clip() {
    return p -> p.block().kind().name().equals("CLIP") && p.block().label().equals(CLIP);
  }

  private void startFromMenu(String title) throws Exception {
    Fx.run(() -> {
      MenuBar bar = (MenuBar) stage.getScene().getRoot().lookup(".menu-bar");
      Menu help =
          bar.getMenus().stream().filter(m -> m.getText().equals("Help")).findFirst().orElseThrow();
      Menu lessons =
          (Menu)
              help.getItems().stream()
                  .filter(i -> "Lessons".equals(i.getText()))
                  .findFirst()
                  .orElseThrow();
      lessons.getItems().stream()
          .filter(i -> title.equals(i.getText()))
          .findFirst()
          .map(MenuItem.class::cast)
          .orElseThrow()
          .fire();
    });
    waitForSample();
    assertEquals(title, text("#lesson-title"));
  }

  private void waitForSample() throws Exception {
    Fx.waitFor(() -> stage.getTitle().startsWith("Sample project"));
    Fx.settle(stage);
    settleSteps();
  }

  /** Lets the lesson look at the window, which it does a moment after a change. */
  private static void settleSteps() throws Exception {
    Fx.run(() -> {});
    Fx.run(() -> {});
  }

  private Node find(String id) {
    return stage.getScene().getRoot().lookup(id);
  }

  private String text(String id) throws Exception {
    return Fx.get(() -> ((Label) find(id)).getText());
  }

  private String nextText() throws Exception {
    return Fx.get(() -> ((Button) find("#lesson-next")).getText());
  }

  private Node focused() throws Exception {
    return Fx.get(() -> stage.getScene().getFocusOwner());
  }

  private boolean isDone() throws Exception {
    return !nextText().equals("Skip");
  }

  /** Waits until the step is done, checks what is explained, and goes on. */
  private void finish(String explanation) throws Exception {
    Fx.waitFor(this::isDone);
    assertTrue(text("#lesson-result").contains(explanation), text("#lesson-result"));
    fire("#lesson-next");
    settleSteps();
  }

  private void fire(String id) throws Exception {
    Fx.run(() -> ((Button) find(id)).fire());
    Fx.settle(stage);
  }

  private void answer(String text) throws Exception {
    Fx.run(() ->
        find("#lesson").lookupAll(".lesson-choice").stream()
            .map(Button.class::cast)
            .filter(b -> b.getText().equals(text))
            .findFirst()
            .orElseThrow()
            .fire());
  }

  private void clickBlock(Predicate<Placed> which, double inBar) throws Exception {
    Fx.settle(stage);
    Fx.run(() -> {
      TimelineView view = (TimelineView) tabs().getTabs().get(0).getContent();
      Placed placed =
          view.currentLayout().blocks().stream().filter(which).findFirst().orElseThrow();
      double[] at = view.onCanvas(placed);
      Node canvas = view.lookup("#timeline-canvas");
      Point2D point = canvas.localToScene(at[0] + inBar, at[1] + 4);
      canvas.fireEvent(
          new MouseEvent(
              MouseEvent.MOUSE_PRESSED,
              point.getX(),
              point.getY(),
              point.getX(),
              point.getY(),
              MouseButton.PRIMARY,
              1,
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
              null));
    });
  }

  private static void press(Node node, KeyCode code) throws Exception {
    Fx.run(() -> {
      node.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, false, false, false));
      node.fireEvent(new KeyEvent(KeyEvent.KEY_RELEASED, "", "", code, false, false, false, false));
    });
  }

  private TabPane tabs() {
    return (TabPane) stage.getScene().getRoot().lookup(".tab-pane");
  }

  private void showTab(int index) throws Exception {
    Fx.run(() -> tabs().getSelectionModel().select(index));
    Fx.settle(stage);
  }

  private void chooseInList(String name) throws Exception {
    Fx.settle(stage);
    Fx.run(() -> {
      MobList list = (MobList) stage.getScene().getRoot().lookup(".tree-view");
      TreeItem<Object> item =
          list.getRoot().getChildren().stream()
              .flatMap(g -> g.getChildren().stream())
              .filter(i -> i.getValue() instanceof AafObject m && name.equals(Display.mob(m)))
              .findFirst()
              .orElseThrow();
      item.getParent().setExpanded(true);
      list.getSelectionModel().select(item);
    });
  }

  /** Opens rows below the selected one in the metadata, and selects the last. */
  @SuppressWarnings("unchecked")
  private void chooseBelowSelection(String... names) throws Exception {
    Fx.run(() -> {
      TreeTableView<Rows.Row> table = (TreeTableView<Rows.Row>) find("#metadata-table");
      TreeItem<Rows.Row> item = table.getSelectionModel().getSelectedItem();
      assertEquals("SourceMob", item.getValue().name());
      for (String name : names) {
        item.setExpanded(true);
        item =
            item.getChildren().stream()
                .filter(i -> i.getValue().name().equals(name))
                .findFirst()
                .orElseThrow();
      }
      table.getSelectionModel().select(item);
    });
  }

  private void chooseFinding(String title, boolean firstPlace) throws Exception {
    Fx.run(() -> {
      CheckView view = (CheckView) tabs().getTabs().get(4).getContent();
      TreeItem<Object> finding =
          view.tree().getRoot().getChildren().stream()
              .flatMap(g -> g.getChildren().stream())
              .filter(i -> i.getValue() instanceof Finding f && f.title().equals(title))
              .findFirst()
              .orElseThrow();
      finding.setExpanded(true);
      view.tree()
          .getSelectionModel()
          .select(firstPlace ? finding.getChildren().getFirst() : finding);
    });
  }
}
