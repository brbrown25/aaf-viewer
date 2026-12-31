package com.bbrownsound.aafviewer.app;

import com.bbrownsound.aafviewer.app.Lesson.Kind;
import com.bbrownsound.aafviewer.app.Lesson.Step;
import java.util.BitSet;
import java.util.function.Supplier;
import javafx.application.Platform;
import javafx.scene.AccessibleRole;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * Leads through a lesson, below the rest of the window.
 *
 * <p>JavaFX has no way to make a screen reader say something by itself. It does read what gets the
 * focus, so a new step and a finished one both move the focus here.
 */
final class LessonView extends VBox {

  private final Supplier<LessonState> state;
  private final Label title = new Label();
  private final Label goal = text("lesson-goal");
  private final Label place = new Label();
  private final ProgressBar progress = new ProgressBar(0);
  private final Label instruction = text("lesson-step");
  private final FlowPane choices = new FlowPane(8, 6);
  private final Label hint = text("lesson-hint");
  private final Label result = text("lesson-result");
  private final Button back = Buttons.make("Back", "Go to the previous step", this::back);
  private final Button help = Buttons.make("Hint", "Show a hint for this step", this::showHint);
  private final Button next = new Button();
  private final BitSet done = new BitSet();
  private Lesson lesson;
  private int index;
  private boolean waiting;

  /**
   * Makes a hidden panel.
   *
   * @param state tells what the window shows now
   */
  LessonView(Supplier<LessonState> state) {
    this.state = state;
    setId("lesson");
    getStyleClass().add("lesson");
    managedProperty().bind(visibleProperty());
    setVisible(false);

    title.setId("lesson-title");
    title.getStyleClass().add("lesson-title");
    goal.getStyleClass().add("faint");
    place.setId("lesson-place");
    progress.setPrefWidth(140);
    progress.setAccessibleText("Steps done");
    instruction.getStyleClass().add("lesson-step");
    result.getStyleClass().add("lesson-result");
    choices.managedProperty().bind(choices.visibleProperty());
    back.setId("lesson-back");
    help.setId("lesson-help");
    next.setId("lesson-next");
    next.setOnAction(e -> next());

    Region space = new Region();
    HBox.setHgrow(space, Priority.ALWAYS);
    Button end = Buttons.make("End lesson", "Close this lesson", this::stop);
    end.setId("lesson-end");
    HBox head = new HBox(12, title, place, progress, space, end);
    head.getStyleClass().add("lesson-row");
    getChildren()
        .addAll(head, goal, instruction, choices, hint, result, new HBox(8, back, help, next));
  }

  private static Label text(String id) {
    Label label = new Label();
    label.setId(id);
    label.setWrapText(true);
    label.setMinHeight(USE_PREF_SIZE);
    label.managedProperty().bind(label.visibleProperty());
    label.setAccessibleRole(AccessibleRole.TEXT);
    label.setFocusTraversable(true);
    return label;
  }

  private static void set(Label label, String text) {
    label.setText(text);
    label.setVisible(!text.isEmpty());
  }

  Lesson lesson() {
    return lesson;
  }

  void start(Lesson newLesson) {
    lesson = newLesson;
    done.clear();
    title.setText(lesson.title());
    set(goal, lesson.goal());
    setVisible(true);
    show(0);
  }

  void stop() {
    lesson = null;
    // A hidden default button would still get the Enter key.
    next.setDefaultButton(false);
    setVisible(false);
  }

  /** Looks again at whether the step is done, once everything has finished changing. */
  void changed() {
    if (lesson != null && !waiting) {
      waiting = true;
      Platform.runLater(() -> {
        waiting = false;
        check();
      });
    }
  }

  private boolean atEnd() {
    return index == lesson.steps().size();
  }

  private void check() {
    if (lesson == null || atEnd() || done.get(index)) {
      return;
    }
    Step step = lesson.steps().get(index);
    if (step.done() != null && state.get().meets(step.done())) {
      finishStep();
    }
  }

  private void show(int newIndex) {
    index = newIndex;
    set(hint, "");
    set(result, "");
    choices.getChildren().clear();
    int count = lesson.steps().size();
    back.setDisable(index == 0);
    if (atEnd()) {
      place.setText("Finished");
      set(
          instruction,
          done.cardinality() == count
              ? "That was the last step, and you did them all."
              : "That was the last step. You did %d of %d. Go back to try the others."
                  .formatted(done.cardinality(), count));
      help.setDisable(true);
    } else {
      Step step = lesson.steps().get(index);
      place.setText("Step %d of %d".formatted(index + 1, count));
      set(instruction, step.text());
      help.setDisable(step.hint().isEmpty());
      step.choices().forEach(c -> choices.getChildren().add(choice(step, c)));
      if (step.done() == null) {
        done.set(index);
      }
      if (done.get(index)) {
        set(result, finished(step));
      }
    }
    choices.setVisible(!choices.getChildren().isEmpty());
    instruction.setAccessibleText(place.getText() + ". " + instruction.getText());
    update();
    instruction.requestFocus();
    changed();
  }

  private Button choice(Step step, String text) {
    Button button = new Button(text);
    button.getStyleClass().add("lesson-choice");
    button.setOnAction(e -> {
      if (text.equals(step.done().what())) {
        finishStep();
      } else if (!done.get(index)) {
        set(
            result,
            "Not “"
                + text
                + "”. Try again"
                + (step.hint().isEmpty() ? "." : ", or ask for a hint."));
        // The text gets the focus so that a screen reader reads it.
        result.requestFocus();
      }
    });
    return button;
  }

  private void finishStep() {
    done.set(index);
    set(result, finished(lesson.steps().get(index)));
    update();
    next.requestFocus();
  }

  private static String finished(Step step) {
    if (step.done() == null) {
      return step.after();
    }
    String word = step.done().kind() == Kind.ANSWER ? "✓ Right." : "✓ Done.";
    return step.after().isEmpty() ? word : word + " " + step.after();
  }

  private void update() {
    progress.setProgress((double) done.cardinality() / lesson.steps().size());
    boolean ready = atEnd() || done.get(index);
    next.setText(atEnd() ? "Close" : ready ? "Next" : "Skip");
    next.setDefaultButton(ready);
    String action = atEnd() ? "Close the lesson" : ready ? "Next step" : "Skip this step";
    next.setAccessibleText(
        ready && !result.getText().isEmpty() ? result.getText() + " " + action : action);
  }

  private void next() {
    if (atEnd()) {
      stop();
    } else {
      show(index + 1);
    }
  }

  private void back() {
    show(index - 1);
  }

  private void showHint() {
    set(hint, "Hint: " + lesson.steps().get(index).hint());
    hint.requestFocus();
  }
}
