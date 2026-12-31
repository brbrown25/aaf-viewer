package com.bbrownsound.aafviewer.app;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bbrownsound.aafviewer.app.TimelineLayout.Placed;
import com.bbrownsound.aafviewer.core.audio.ClipSound;
import com.bbrownsound.aafviewer.core.audio.Sound;
import com.bbrownsound.aafviewer.core.timeline.Block;
import com.bbrownsound.aafviewer.core.timeline.Track;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.Semaphore;
import java.util.concurrent.atomic.AtomicInteger;
import javafx.application.ColorScheme;
import javafx.geometry.Orientation;
import javafx.scene.Node;
import javafx.scene.canvas.Canvas;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollBar;
import javafx.scene.control.TabPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.image.WritableImage;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.shape.Line;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Playing included sound and its waveforms, in the real window but without a sound output. */
class SoundTest {

  private static final Path ROOT = Path.of(System.getProperty("aaf.samples"));
  private static final Path INCLUDED =
      ROOT.resolve("aaf-sdk/generated/ExportSimpleComposition.aaf");
  private static final Path LINKED = ROOT.resolve("opentimelineio/transitions.aaf");

  private final Silent output = new Silent();
  private Stage stage;
  private MainWindow window;

  /** Keeps what it is given. It takes one piece for each permit, so that a test sets the pace. */
  private static final class Silent implements SoundOutput {

    private final Semaphore permits = new Semaphore(0);
    private final ByteArrayOutputStream heard = new ByteArrayOutputStream();
    private volatile String problem;
    private final AtomicInteger opened = new AtomicInteger();
    private final AtomicInteger closed = new AtomicInteger();
    private volatile int sampleRate;
    private volatile long frames;

    @Override
    public Playing open(int rate, int channels) throws IOException {
      if (problem != null) {
        throw new IOException(problem);
      }
      sampleRate = rate;
      frames = 0;
      opened.incrementAndGet();
      return new Playing() {
        @Override
        public void write(byte[] data, int length) {
          permits.acquireUninterruptibly();
          synchronized (heard) {
            heard.write(data, 0, length);
          }
          frames += length / (2 * channels);
        }

        @Override
        public long played() {
          return frames;
        }

        @Override
        public void finish() {}

        @Override
        public void close() {
          closed.incrementAndGet();
        }
      };
    }
  }

  @BeforeAll
  static void startToolkit() throws Exception {
    Fx.start();
  }

  @BeforeEach
  void openWindow() throws Exception {
    Fx.run(() -> {
      stage = new Stage();
      window = new MainWindow(stage, null, output);
      stage.show();
    });
    open(INCLUDED);
  }

  @AfterEach
  void closeWindow() throws Exception {
    output.permits.release(100_000);
    Fx.run(() -> {
      window.closeDocument();
      stage.close();
    });
    waitForNoThreads();
  }

  @Test
  void playsOnlyThePartThatTheClipUses() throws Exception {
    assertTrue(play().isDisabled());
    Placed clip = selectClip(1);
    assertFalse(play().isDisabled());
    assertEquals(
        "Included sound: WAV, 11.025 kHz, 8-bit, mono. You can play it here.",
        ((Label) node("#inspector-sound")).getText());

    output.permits.release(4);
    Fx.run(() -> play().fire());
    assertEquals("Stop", Fx.get(() -> play().getText()));
    Fx.waitFor(() -> output.frames == 4096);
    Fx.waitFor(() -> playhead().isVisible() && Math.abs(playhead().getStartX() - at(clip)) < 1);

    output.permits.release(100);
    Fx.waitFor(() -> play().getText().equals("Play"));
    assertFalse(playhead().isVisible());
    assertEquals(11025, output.sampleRate);
    try (Document copy = Document.open(INCLUDED, "copy")) {
      // Every clip in this file uses the same part of the same sound.
      Block same =
          copy.timeline(copy.main().orElseThrow()).tracks().getFirst().lane().blocks().get(1);
      ClipSound sound = copy.sounds().of(same.object()).orElseThrow();
      assertEquals(sound.frames(), output.frames);
      assertArrayEquals(expected(sound), output.heard.toByteArray());
    }
    assertEquals(1, output.closed.get());
  }

  @Test
  void stopsAtOnce() throws Exception {
    selectClip(0);
    key(KeyCode.P);
    Fx.waitFor(() -> output.opened.get() == 1);
    assertEquals("Stop", play().getText());
    key(KeyCode.P);
    assertEquals("Play", play().getText());
    output.permits.release(1);
    Fx.waitFor(() -> output.closed.get() == 1);
    assertTrue(output.frames <= 1024);
  }

  @Test
  void stopsWithTheFileAndTheWindow() throws Exception {
    selectClip(0);
    Fx.run(() -> play().fire());
    Fx.waitFor(() -> output.opened.get() == 1);
    Fx.run(() -> window.closeDocument());
    output.permits.release(1);
    Fx.waitFor(() -> output.closed.get() == 1);

    open(INCLUDED);
    selectClip(0);
    Fx.run(() -> play().fire());
    Fx.waitFor(() -> output.opened.get() == 2);
    Fx.run(() -> stage.close());
    output.permits.release(1);
    Fx.waitFor(() -> output.closed.get() == 2);
  }

  @Test
  void anotherMobStopsIt() throws Exception {
    selectClip(0);
    Fx.run(() -> play().fire());
    Fx.waitFor(() -> output.opened.get() == 1);
    Fx.run(() -> ((Button) node("#inspector-open")).fire());
    assertEquals("Play", play().getText());
    output.permits.release(1);
    Fx.waitFor(() -> output.closed.get() == 1);
  }

  @Test
  void saysWhenThereIsNoSoundOutput() throws Exception {
    output.problem = "This computer has no sound output that can play it.";
    selectClip(0);
    Fx.run(() -> play().fire());
    Fx.waitFor(() -> status().startsWith("The clip cannot be played. This computer has no"));
    assertEquals("Play", play().getText());
  }

  @Test
  void spaceOpensAClipAndDoesNotPlayIt() throws Exception {
    Placed clip = selectClip(0);
    key(KeyCode.SPACE);
    assertTrue(Fx.get(() -> view().currentLayout().find(clip.block()).detailsHeight() > 0));
    assertEquals(0, output.opened.get());
  }

  @Test
  void playsWithTheFocusOutsideTheTimelineButNotInAnotherTab() throws Exception {
    selectClip(0);
    Button play = play();
    TabPane tabs = (TabPane) node(".tab-pane");
    Fx.run(() -> tabs.getSelectionModel().select(2));
    Fx.run(() -> node("#metadata-search").fireEvent(pressed(KeyCode.P)));
    assertEquals("Play", play.getText());
    Fx.run(() -> tabs.getSelectionModel().select(0));
    Fx.run(() -> node("#inspector-open").fireEvent(pressed(KeyCode.P)));
    assertEquals("Stop", play.getText());
  }

  @Test
  void aClickInTheToolBarLeavesTheKeysToTheTimeline() throws Exception {
    selectClip(0);
    Fx.run(() -> {
      node("#waveforms").requestFocus();
      node("#waveforms")
          .fireEvent(
              new MouseEvent(
                  MouseEvent.MOUSE_CLICKED,
                  1,
                  1,
                  1,
                  1,
                  MouseButton.PRIMARY,
                  1,
                  false,
                  false,
                  false,
                  false,
                  false,
                  false,
                  false,
                  false,
                  false,
                  true,
                  null));
    });
    assertEquals(canvas(), Fx.get(() -> stage.getScene().getFocusOwner()));
  }

  @Test
  void linkedSoundIsNamedAndNotPlayed() throws Exception {
    open(LINKED);
    Block effect =
        Fx.get(() ->
            view().currentLayout().blocks().stream()
                .map(Placed::block)
                .filter(b -> b.label().contains("Audio Pan"))
                .findFirst()
                .orElseThrow());
    Fx.run(() -> view().toggle(effect));
    Placed clip =
        Fx.get(() ->
            view().currentLayout().blocks().stream()
                .filter(p -> p.block().kind() == Block.Kind.CLIP)
                .filter(p -> p.track().kind() == Track.Kind.SOUND)
                .findFirst()
                .orElseThrow());
    Fx.run(() -> view().select(clip));
    assertTrue(((Label) node("#inspector-sound")).getText().startsWith("Linked sound"));
    assertTrue(play().isDisabled());
  }

  @Test
  void drawsWaveforms() throws Exception {
    Fx.run(() -> window.applyColors(ColorScheme.LIGHT));
    Placed clip = selectClip(4);
    ToggleButton toggle = (ToggleButton) node("#waveforms");
    WritableImage[] without = new WritableImage[1];
    Fx.run(() -> {
      toggle.fire();
      without[0] = canvas().snapshot(null, null);
      toggle.fire();
    });
    Fx.waitFor(() -> differences(without[0], canvas().snapshot(null, null)) > 1000);
    Fx.run(() -> view().zoom(4));
    output.permits.release(5);
    Fx.run(() -> play().fire());
    Fx.waitFor(() -> output.frames == 5120);
    Fx.waitFor(() -> playhead().isVisible() && Math.abs(playhead().getStartX() - at(clip)) < 1);
    Fx.screenshot(stage, "waveforms");
    Fx.run(() -> window.applyColors(ColorScheme.DARK));
    Fx.screenshot(stage, "waveforms-dark");
  }

  private void open(Path file) throws Exception {
    Fx.run(() -> window.open(file));
    Fx.waitFor(() -> file.endsWith(stage.getTitle().replace(" – AAF Viewer", "")));
    Fx.settle(stage);
  }

  private Placed selectClip(int index) throws Exception {
    return Fx.get(() -> {
      List<Placed> clips =
          view().currentLayout().blocks().stream()
              .filter(p -> p.block().kind() == Block.Kind.CLIP)
              .toList();
      view().select(clips.get(index));
      return clips.get(index);
    });
  }

  /** Where the playhead belongs, from what was heard. */
  private double at(Placed clip) {
    double seconds =
        clip.track().seconds(clip.block().start()) + (double) output.frames / output.sampleRate;
    double scrolled =
        view().lookupAll(".scroll-bar").stream()
            .map(ScrollBar.class::cast)
            .filter(b -> b.getOrientation() == Orientation.HORIZONTAL)
            .findFirst()
            .orElseThrow()
            .getValue();
    return 128 + view().currentLayout().x(seconds) - scrolled;
  }

  /** The samples of a clip with 16 bits. */
  private static byte[] expected(ClipSound sound) throws IOException {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    float[] samples = new float[1000];
    long left = sound.frames();
    try (Sound.Reader reader = sound.sound().read(sound.start())) {
      while (left > 0) {
        int read = (int) Math.min(left, reader.read(samples));
        for (int i = 0; i < read; i++) {
          int value = Math.round(samples[i] * Short.MAX_VALUE);
          out.write(value);
          out.write(value >> 8);
        }
        left -= read;
      }
    }
    return out.toByteArray();
  }

  private static void waitForNoThreads() throws Exception {
    Fx.waitFor(() ->
        Thread.getAllStackTraces().keySet().stream()
            .noneMatch(t -> t.getName().matches("aaf-viewer-(player|waveforms)")));
  }

  private static int differences(WritableImage one, WritableImage other) {
    assertNotEquals(0, one.getWidth());
    int count = 0;
    for (int y = 0; y < (int) one.getHeight(); y++) {
      for (int x = 0; x < (int) one.getWidth(); x++) {
        if (one.getPixelReader().getArgb(x, y) != other.getPixelReader().getArgb(x, y)) {
          count++;
        }
      }
    }
    return count;
  }

  private void key(KeyCode code) throws Exception {
    Fx.run(() -> canvas().fireEvent(pressed(code)));
  }

  private static KeyEvent pressed(KeyCode code) {
    return new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, false, false, false);
  }

  private TimelineView view() {
    return (TimelineView) stage.getScene().lookup(".timeline");
  }

  private Canvas canvas() {
    return (Canvas) node("#timeline-canvas");
  }

  private Button play() {
    return (Button) node("#play");
  }

  private Line playhead() {
    return (Line) node("#playhead");
  }

  private String status() {
    return ((Label) stage.getScene().lookup(".timeline .status")).getText();
  }

  private Node node(String selector) {
    return stage.getScene().lookup(selector);
  }
}
