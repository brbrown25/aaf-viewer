package com.bbrownsound.aafviewer.app;

import com.bbrownsound.aafviewer.core.AafObject;
import com.bbrownsound.aafviewer.core.check.CheckReport;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import javafx.application.ColorScheme;
import javafx.application.HostServices;
import javafx.application.Platform;
import javafx.beans.value.ChangeListener;
import javafx.beans.value.WeakChangeListener;
import javafx.concurrent.Task;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ChoiceDialog;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuBar;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.SplitPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.image.Image;
import javafx.scene.input.DragEvent;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import javafx.stage.WindowEvent;

/** The window: a list of mobs, the timeline and metadata views, and the inspector. */
final class MainWindow {

  private static final String SITE = "https://brbrown25.github.io/aaf-viewer/";
  private static final String DARK = "dark";
  private static final String STYLES =
      Objects.requireNonNull(MainWindow.class.getResource("app.css")).toExternalForm();
  private static final String SAMPLE_TITLE = "Sample project";

  private final Stage stage;
  private final HostServices services;
  private final BorderPane root = new BorderPane();
  private final Label problems = new Label();
  private final MobList mobList = new MobList(this::chooseMob);
  private final TimelineView timelineView = new TimelineView(this::select);
  private final ConnectionsView connectionsView = new ConnectionsView(this::select);
  private final MetadataView metadataView = new MetadataView(this::select);
  private final ClassModelView classModelView = new ClassModelView(this::select);
  private final CheckView checkView =
      new CheckView(this::select, this::showOnTimeline, this::showInMetadata, this::chooseReport);
  private final Inspector inspector = new Inspector(this::follow);
  private final Tab timelineTab = new Tab("Timeline", timelineView);
  private final Tab connectionsTab = new Tab("Connections", connectionsView);
  private final Tab metadataTab = new Tab("Metadata", metadataView);
  private final Tab classModelTab = new Tab("Class model", classModelView);
  private final Tab checkTab = new Tab("Check", checkView);
  private final TabPane tabs = new TabPane();
  private final LessonView lessonView = new LessonView(this::lessonState);
  private final StackPane center = new StackPane();
  private final SplitPane panes = new SplitPane();
  private final MenuItem close = item("Close File", "Shortcut+W", this::closeDocument);
  private final MenuItem export = item("Export Lists…", "Shortcut+E", this::chooseExport);

  /** The preferences outlive the window, so they get only a weak hold on this. */
  private final ChangeListener<ColorScheme> colorListener = (o, was, is) -> applyColors(is);

  private final MenuItem compare = item("Compare With…", null, this::chooseOther);
  private ComparisonWindow comparison;
  private final MenuItem report = item("Export Check Report…", null, this::chooseReport);
  private Document document;
  private AafObject selected;
  private AafObject shown;
  private int loads;

  MainWindow(Stage stage, HostServices services) {
    this.stage = stage;
    this.services = services;

    tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
    tabs.getTabs().addAll(timelineTab, connectionsTab, metadataTab, classModelTab, checkTab);
    tabs.getSelectionModel().selectedItemProperty().addListener((o, was, is) -> tabShown());

    panes.getItems().addAll(mobList, tabs, inspector);
    panes.setDividerPositions(0.18, 0.76);
    SplitPane.setResizableWithParent(mobList, false);
    SplitPane.setResizableWithParent(inspector, false);

    problems.setId("problems");
    problems.getStyleClass().add("problems");
    problems.setWrapText(true);
    problems.setMaxWidth(Double.MAX_VALUE);
    problems.managedProperty().bind(problems.visibleProperty());
    problems.setVisible(false);

    root.setTop(new VBox(menuBar(), problems));
    root.setCenter(center);
    root.setBottom(lessonView);
    timelineView.setOnLayout(lessonView::changed);
    checkView
        .tree()
        .getSelectionModel()
        .selectedItemProperty()
        .addListener((o, was, is) -> lessonView.changed());
    center.getChildren().setAll(welcome());

    Scene scene = new Scene(root, 1280, 800);
    scene.getStylesheets().add(STYLES);
    scene.addEventHandler(DragEvent.DRAG_OVER, this::dragOver);
    scene.addEventHandler(DragEvent.DRAG_DROPPED, this::dropped);
    // JavaFX tells the macOS menu bar that Zoom Out has a dash for a key, not a minus, so the menu
    // never gets it. The others are the keys that people also expect to zoom.
    shortcut(scene, "Shortcut+Minus", () -> zoom(1 / 1.5));
    shortcut(scene, "Shortcut+Subtract", () -> zoom(1 / 1.5));
    shortcut(scene, "Shortcut+Add", () -> zoom(1.5));
    shortcut(scene, "Shortcut+Shift+Equals", () -> zoom(1.5));
    applyColors(Platform.getPreferences().getColorScheme());
    Platform.getPreferences()
        .colorSchemeProperty()
        .addListener(new WeakChangeListener<>(colorListener));

    stage.setScene(scene);
    // The app ends with its last window, so this one must not leave the other open.
    stage.addEventHandler(WindowEvent.WINDOW_HIDDEN, e -> closeComparison());
    stage.setTitle("AAF Viewer");
    stage
        .getIcons()
        .add(
            new Image(
                Objects.requireNonNull(MainWindow.class.getResource("icon.png")).toExternalForm()));
    stage.setMinWidth(720);
    stage.setMinHeight(480);
  }

  private MenuBar menuBar() {
    close.setDisable(true);
    export.setDisable(true);
    compare.setDisable(true);
    report.disableProperty().bind(close.disableProperty());
    Menu file =
        new Menu(
            "File",
            null,
            item("Open…", "Shortcut+O", this::chooseFile),
            item("Open Sample Project", null, this::openSample),
            compare,
            new SeparatorMenuItem(),
            export,
            report,
            close,
            item("Quit", "Shortcut+Q", Platform::exit));
    Menu view =
        new Menu(
            "View",
            null,
            item("Timeline", "Shortcut+1", () -> showTab(timelineTab)),
            item("Connections", "Shortcut+2", () -> showTab(connectionsTab)),
            item("Metadata", "Shortcut+3", () -> showTab(metadataTab)),
            item("Class Model", "Shortcut+4", () -> showTab(classModelTab)),
            item("Check", "Shortcut+5", () -> showTab(checkTab)),
            new SeparatorMenuItem(),
            item("Zoom In", "Shortcut+Equals", () -> zoom(1.5)),
            item("Zoom Out", "Shortcut+Minus", () -> zoom(1 / 1.5)),
            item("Fit", "Shortcut+0", this::fit));
    Menu help =
        new Menu(
            "Help",
            null,
            lessonMenu(),
            item("Documentation", "F1", () -> services.showDocument(SITE)),
            item("About AAF Viewer", null, this::about));
    MenuBar bar = new MenuBar(file, view, help);
    bar.setUseSystemMenuBar(true);
    return bar;
  }

  private static void shortcut(Scene scene, String key, Runnable action) {
    scene.getAccelerators().put(KeyCombination.valueOf(key), action);
  }

  private static MenuItem item(String text, String key, Runnable action) {
    MenuItem item = new MenuItem(text);
    if (key != null) {
      item.setAccelerator(KeyCombination.valueOf(key));
    }
    item.setOnAction(e -> action.run());
    return item;
  }

  private VBox welcome() {
    Label title = new Label("See what is inside an AAF file");
    title.getStyleClass().add("welcome-title");
    Label text =
        new Label(
            "Open a file, or drop one here. The viewer only reads files and never changes them.");
    text.setWrapText(true);
    Button open = new Button("Open a file…");
    open.setDefaultButton(true);
    open.setOnAction(e -> chooseFile());
    Button sample = new Button("Open the sample project");
    sample.setId("open-sample");
    sample.setOnAction(e -> openSample());
    MenuButton lessons = new MenuButton("Start a lesson");
    lessons.setId("start-lesson");
    lessons.getItems().setAll(lessonItems());
    VBox box = new VBox(14, title, text, open, sample, lessons);
    box.setAlignment(Pos.CENTER);
    box.getStyleClass().add("welcome");
    return box;
  }

  void applyColors(ColorScheme scheme) {
    boolean dark = scheme == ColorScheme.DARK;
    root.getStyleClass().remove(DARK);
    if (dark) {
      root.getStyleClass().add(DARK);
    }
    Palette palette = dark ? Palette.DARK : Palette.LIGHT;
    timelineView.setPalette(palette);
    connectionsView.graph().setPalette(palette);
    classModelView.graph().setPalette(palette);
    if (comparison != null) {
      comparison.applyColors(dark, palette);
    }
  }

  // Opening files

  private void chooseFile() {
    File file = askForFile("Open an AAF file");
    if (file != null) {
      open(file.toPath());
    }
  }

  private void chooseOther() {
    File file = askForFile("Compare with another AAF file");
    if (file != null) {
      compareWith(file.toPath());
    }
  }

  private File askForFile(String title) {
    FileChooser chooser = new FileChooser();
    chooser.setTitle(title);
    chooser
        .getExtensionFilters()
        .addAll(
            new FileChooser.ExtensionFilter("AAF files", "*.aaf", "*.AAF"),
            new FileChooser.ExtensionFilter("All files", "*.*"));
    return chooser.showOpenDialog(stage);
  }

  /** Opens another version next to the open file, in a window of its own. */
  void compareWith(Path path) {
    Document open = document;
    String title = String.valueOf(path.getFileName());
    Task<Document> task =
        new Task<>() {
          @Override
          protected Document call() throws IOException {
            return Document.open(path, title);
          }
        };
    task.setOnSucceeded(e -> {
      Document other = task.getValue();
      AafObject mob = shown;
      if (open != document || mob == null || other.main().isEmpty()) {
        closeQuietly(other);
        if (open == document) {
          fail(
              "Could not compare with " + title,
              new IOException("There is no sequence to compare."));
        }
        return;
      }
      closeComparison();
      // Anything but a sequence in the list, such as a clip, would be an odd thing to start with.
      AafObject start = mob.isA("CompositionMob") ? mob : open.main().orElse(mob);
      comparison = new ComparisonWindow(open, start, other, STYLES);
      applyColors(root.getStyleClass().contains(DARK) ? ColorScheme.DARK : ColorScheme.LIGHT);
      comparison.show();
    });
    task.setOnFailed(e -> fail("Could not open " + title, task.getException()));
    Thread.ofVirtual().name("open-other-file").start(task);
  }

  private void closeComparison() {
    if (comparison != null) {
      comparison.close();
      comparison = null;
    }
  }

  ComparisonWindow comparison() {
    return comparison;
  }

  void open(Path path) {
    open(path, String.valueOf(path.getFileName()));
  }

  void openSample() {
    try (InputStream in =
        Objects.requireNonNull(MainWindow.class.getResourceAsStream("sample.aaf"))) {
      Path copy = Files.createTempFile("aaf-viewer-sample", ".aaf");
      copy.toFile().deleteOnExit();
      Files.copy(in, copy, StandardCopyOption.REPLACE_EXISTING);
      open(copy, SAMPLE_TITLE);
    } catch (IOException e) {
      fail("Could not open " + SAMPLE_TITLE, e);
    }
  }

  private void open(Path path, String title) {
    int load = ++loads;
    Task<Document> task =
        new Task<>() {
          @Override
          protected Document call() throws IOException {
            return Document.open(path, title);
          }
        };
    task.setOnSucceeded(e -> {
      // Opening a second file while the first is loading leaves only the second.
      if (load == loads) {
        show(task.getValue());
      } else {
        closeQuietly(task.getValue());
      }
    });
    task.setOnFailed(e -> {
      if (load == loads) {
        center.getChildren().setAll(document == null ? welcome() : panes);
        fail("Could not open " + title, task.getException());
      }
    });
    center.getChildren().setAll(new ProgressIndicator());
    Thread.ofVirtual().name("open-file").start(task);
  }

  /** Makes a message box in the colours of the window, which it does not take on by itself. */
  private Alert alert(Alert.AlertType type, String title) {
    Alert alert = new Alert(type);
    prepare(alert, title);
    return alert;
  }

  private void prepare(Dialog<?> dialog, String title) {
    dialog.initOwner(stage);
    dialog.setTitle(title);
    dialog.getDialogPane().getStylesheets().add(STYLES);
    if (root.getStyleClass().contains(DARK)) {
      dialog.getDialogPane().getStyleClass().add(DARK);
    }
  }

  // Exporting

  private void chooseExport() {
    ChoiceDialog<ListExport> dialog = new ChoiceDialog<>(ListExport.CLIPS, ListExport.values());
    prepare(dialog, "Export Lists");
    dialog.setHeaderText("Export lists from " + document.name(shown));
    dialog.setContentText("What to export:");
    dialog.showAndWait().ifPresent(this::chooseExportFile);
  }

  private void chooseExportFile(ListExport choice) {
    FileChooser chooser = new FileChooser();
    chooser.setTitle("Export " + choice);
    chooser.setInitialFileName(choice.fileName(document.name(shown)));
    chooser
        .getExtensionFilters()
        .add(new FileChooser.ExtensionFilter(choice.toString(), "*." + choice.extension()));
    File file = chooser.showSaveDialog(stage);
    if (file != null) {
      export(choice, file.toPath());
    }
  }

  void export(ListExport choice, Path target) {
    try {
      choice.write(document, shown, target);
    } catch (IOException e) {
      fail("Could not export to " + target.getFileName(), e);
    }
  }

  private void fail(String header, Throwable error) {
    Alert alert = alert(Alert.AlertType.ERROR, "AAF Viewer");
    alert.setHeaderText(header);
    alert.setContentText(
        error instanceof OutOfMemoryError
            ? "The file is too large for the memory this app may use."
            : Objects.requireNonNullElse(error.getMessage(), error.toString()));
    alert.show();
  }

  private void show(Document opened) {
    clear();
    if (lessonView.lesson() != null
        && lessonView.lesson().usesSample()
        && !opened.title().equals(SAMPLE_TITLE)) {
      lessonView.stop();
    }
    document = opened;
    stage.setTitle(opened.title() + " – AAF Viewer");
    close.setDisable(false);
    compare.setDisable(false);
    showProblems(opened.file().problems());
    center.getChildren().setAll(panes);
    mobList.show(opened.mobs().mobs());
    metadataView.show(opened.file().root());
    classModelView.show(opened.file());
    opened.main().ifPresentOrElse(this::openMob, () -> showTab(metadataTab));
  }

  private void showProblems(List<String> found) {
    problems.setVisible(!found.isEmpty());
    if (!found.isEmpty()) {
      String more = found.size() > 3 ? " … and %d more.".formatted(found.size() - 3) : "";
      problems.setText(
          "Parts of this file are damaged and are not shown. "
              + String.join(" ", found.subList(0, Math.min(3, found.size())))
              + more);
    }
  }

  void closeDocument() {
    loads++;
    clear();
    lessonView.stop();
    stage.setTitle("AAF Viewer");
    center.getChildren().setAll(welcome());
  }

  private void clear() {
    selected = null;
    shown = null;
    timelineView.show(null);
    connectionsView.show(null, null);
    metadataView.show(null);
    classModelView.show(null);
    checkView.show(null);
    inspector.show(null, null, null);
    mobList.setRoot(null);
    problems.setVisible(false);
    close.setDisable(true);
    export.setDisable(true);
    compare.setDisable(true);
    closeComparison();
    if (document != null) {
      closeQuietly(document);
      document = null;
    }
  }

  private static void closeQuietly(Document document) {
    try {
      document.close();
    } catch (IOException e) {
      // Nothing was written, so there is nothing to lose.
    }
  }

  // Selecting

  private void showTab(Tab tab) {
    tabs.getSelectionModel().select(tab);
  }

  private boolean isShown(Tab tab) {
    return tabs.getSelectionModel().getSelectedItem() == tab;
  }

  /** Diagrams are made only when someone looks at them, because that can take a moment. */
  private void tabShown() {
    metadataView.reveal(selected);
    if (document != null && isShown(connectionsTab)) {
      connectionsView.show(document.connections(), shown);
      connectionsView.highlight(selected);
    } else if (document != null && isShown(classModelTab)) {
      classModelView.refreshIfStale();
      classModelView.highlight(selected);
    } else if (document != null && isShown(checkTab)) {
      checkView.show(document.check());
    }
    lessonView.changed();
  }

  private void zoom(double factor) {
    if (isShown(connectionsTab)) {
      connectionsView.graph().zoom(factor);
    } else if (isShown(classModelTab)) {
      classModelView.graph().zoom(factor);
    } else {
      timelineView.zoom(factor);
    }
  }

  void fit() {
    if (isShown(connectionsTab)) {
      connectionsView.graph().fit();
    } else if (isShown(classModelTab)) {
      classModelView.graph().fit();
    } else {
      timelineView.fit();
    }
  }

  /** Shows a mob that was chosen in the list, in the diagram if that is what is open. */
  private void chooseMob(AafObject mob) {
    if (isShown(connectionsTab)) {
      setMob(mob);
      connectionsView.show(document.connections(), mob);
      select(mob);
    } else {
      openMob(mob);
    }
  }

  /** Goes from a clip to its source: in the diagram if that is open, or else on a timeline. */
  private void follow(AafObject mob) {
    if (isShown(connectionsTab) && mob != selected) {
      select(mob);
    } else {
      openMob(mob);
    }
  }

  private void openMob(AafObject mob) {
    setMob(mob);
    showTab(timelineTab);
    select(mob);
  }

  private void setMob(AafObject mob) {
    shown = mob;
    export.setDisable(false);
    selected = null;
    timelineView.show(document.timeline(mob));
    mobList.reveal(mob);
  }

  private void select(AafObject object) {
    if (object == selected) {
      return;
    }
    selected = object;
    inspector.show(object, document, shown);
    timelineView.highlight(object);
    connectionsView.highlight(object);
    classModelView.highlight(object);
    metadataView.reveal(object);
    lessonView.changed();
  }

  /** Goes to an object on the timeline of its mob, or to the nearest block that holds it. */
  private void showOnTimeline(AafObject object) {
    AafObject mob = CheckView.mobOf(object);
    openMob(mob);
    AafObject nearest = object;
    while (nearest != mob && !timelineView.hasBlock(nearest)) {
      nearest = nearest.parent();
    }
    select(nearest);
  }

  private void showInMetadata(AafObject object) {
    select(object);
    showTab(metadataTab);
  }

  // Lessons

  private Menu lessonMenu() {
    Menu menu = new Menu("Lessons");
    menu.getItems().setAll(lessonItems());
    return menu;
  }

  private List<MenuItem> lessonItems() {
    List<MenuItem> items = new ArrayList<>();
    Lessons.builtIn().forEach(l -> items.add(item(l.title(), null, () -> startLesson(l))));
    items.add(new SeparatorMenuItem());
    items.add(item("Open Lesson File…", null, this::chooseLesson));
    return items;
  }

  private void chooseLesson() {
    FileChooser chooser = new FileChooser();
    chooser.setTitle("Open a lesson");
    chooser
        .getExtensionFilters()
        .addAll(
            new FileChooser.ExtensionFilter("Lessons", "*.txt"),
            new FileChooser.ExtensionFilter("All files", "*.*"));
    File file = chooser.showOpenDialog(stage);
    if (file != null) {
      openLesson(file.toPath());
    }
  }

  void openLesson(Path path) {
    try {
      startLesson(LessonReader.read(path));
    } catch (IOException e) {
      fail("Could not open the lesson " + path.getFileName(), e);
    }
  }

  private void startLesson(Lesson lesson) {
    if (lesson.usesSample()) {
      // So that nothing chosen earlier counts as a step that is done.
      closeDocument();
      showTab(timelineTab);
      openSample();
    }
    lessonView.start(lesson);
  }

  private LessonState lessonState() {
    return new LessonState(
        document,
        tabs.getSelectionModel().getSelectedItem().getText(),
        selected,
        timelineView.currentLayout(),
        checkView.selectedFinding());
  }

  // The report of the check

  private void chooseReport() {
    FileChooser chooser = new FileChooser();
    chooser.setTitle("Export the report");
    chooser.setInitialFileName(document.title().replaceAll("(?i)\\.aaf$", "") + " check.html");
    chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Web page", "*.html"));
    File file = chooser.showSaveDialog(stage);
    if (file != null) {
      exportReport(file.toPath());
    }
  }

  void exportReport(Path path) {
    String page =
        CheckReport.html(document.check(), document.file(), document.title(), LocalDate.now());
    try {
      ListExport.save(page.getBytes(StandardCharsets.UTF_8), path, document);
    } catch (IOException e) {
      fail("Could not save the report", e);
    }
  }

  // Drag and drop

  private void dragOver(DragEvent event) {
    if (dragged(event) != null) {
      event.acceptTransferModes(TransferMode.COPY);
    }
    event.consume();
  }

  private void dropped(DragEvent event) {
    File file = dragged(event);
    if (file != null) {
      open(file.toPath());
    }
    event.setDropCompleted(file != null);
    event.consume();
  }

  private static File dragged(DragEvent event) {
    return event.getDragboard().getFiles().stream()
        .filter(f -> f.getName().toLowerCase(Locale.ROOT).endsWith(".aaf"))
        .findFirst()
        .orElse(null);
  }

  private void about() {
    String version =
        Objects.requireNonNullElse(
            MainWindow.class.getPackage().getImplementationVersion(), "development version");
    Alert alert = alert(Alert.AlertType.INFORMATION, "About AAF Viewer");
    alert.setHeaderText("AAF Viewer " + version);
    alert.setContentText(
        "Shows what is inside an AAF file.\n\nApache License 2.0. The sample project comes from "
            + "OpenTimelineIO, under the same license.\n\n"
            + SITE);
    alert.show();
  }
}
