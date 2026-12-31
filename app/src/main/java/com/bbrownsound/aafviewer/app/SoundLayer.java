package com.bbrownsound.aafviewer.app;

import com.bbrownsound.aafviewer.app.TimelineLayout.Placed;
import com.bbrownsound.aafviewer.core.audio.ClipSound;
import com.bbrownsound.aafviewer.core.audio.Peaks;
import com.bbrownsound.aafviewer.core.audio.Sounds;
import com.bbrownsound.aafviewer.core.timeline.Block;
import com.bbrownsound.aafviewer.core.timeline.Track;
import java.util.function.Consumer;
import javafx.animation.AnimationTimer;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Button;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.Tooltip;

/** The sound of the clips on a timeline: waveforms, and playing the selected clip. */
final class SoundLayer {

  /** A waveform on a narrower block would be noise. */
  private static final double NARROWEST = 8;

  private final Runnable redraw;
  private final Player player;
  private final Button play =
      Buttons.make("Play", "Play or stop the selected clip (P)", this::playOrStop);
  private final ToggleButton shown = new ToggleButton("Waveforms");
  private final AnimationTimer timer;
  private Sounds sounds;
  private Waveforms waveforms;
  private Block selected;
  private Track selectedTrack;
  private double playedFrom;

  /**
   * Makes a layer without sounds.
   *
   * @param redraw draws the timeline again
   * @param moved called while the playhead moves
   * @param message shows a person what went wrong
   */
  SoundLayer(SoundOutput output, Runnable redraw, Runnable moved, Consumer<String> message) {
    this.redraw = redraw;
    player =
        new Player(
            output,
            problem -> {
              if (problem != null) {
                message.accept("The clip cannot be played. " + problem);
              }
              changed();
            });
    timer =
        new AnimationTimer() {
          @Override
          public void handle(long now) {
            moved.run();
          }
        };
    play.setId("play");
    play.setMinWidth(56);
    shown.setId("waveforms");
    shown.setSelected(true);
    String hint = "Show the sound that is included in the file";
    shown.setTooltip(new Tooltip(hint));
    shown.setAccessibleText(hint);
    shown.setOnAction(e -> redraw.run());
    update(null, null);
  }

  Button playButton() {
    return play;
  }

  ToggleButton waveformsButton() {
    return shown;
  }

  /** Uses the sounds of a file, or of none. */
  void use(Sounds newSounds) {
    if (newSounds != sounds) {
      stop();
      if (waveforms != null) {
        waveforms.close();
      }
      sounds = newSounds;
      waveforms = sounds == null ? null : new Waveforms(redraw);
      update(null, null);
    }
  }

  /** Follows the selection, just before everything is drawn. */
  void update(Block block, Track track) {
    selected = block;
    selectedTrack = track;
    if (waveforms != null) {
      waveforms.startDrawing();
    }
    play.setText(player.isPlaying() ? "Stop" : "Play");
    play.setDisable(!player.isPlaying() && !isPlayable(sound(block)));
  }

  void playOrStop() {
    if (player.isPlaying()) {
      stop();
      return;
    }
    ClipSound sound = sound(selected);
    if (isPlayable(sound)) {
      playedFrom = selectedTrack.seconds(selected.start());
      player.play(sound);
      timer.start();
      changed();
    }
  }

  void stop() {
    if (player.isPlaying()) {
      player.stop();
      changed();
    }
  }

  private void changed() {
    if (!player.isPlaying()) {
      timer.stop();
    }
    redraw.run();
  }

  /** The moment on the timeline that is heard now, in seconds, or not a number in silence. */
  double playhead() {
    return player.isPlaying() ? playedFrom + player.seconds() : Double.NaN;
  }

  private ClipSound sound(Block block) {
    return sounds == null || block == null || block.kind() != Block.Kind.CLIP
        ? null
        : sounds.of(block.object()).orElse(null);
  }

  private static boolean isPlayable(ClipSound sound) {
    return sound != null && sound.isPlayable();
  }

  /**
   * Draws the waveform of a clip, if it has one.
   *
   * @param left the first pixel of the content that is in view
   * @param right the last one
   * @return whether there was anything to draw
   */
  boolean draw(
      GraphicsContext g,
      Palette palette,
      TimelineLayout layout,
      Placed placed,
      double left,
      double right) {
    if (!shown.isSelected() || placed.width() < NARROWEST) {
      return false;
    }
    ClipSound sound = sound(placed.block());
    Peaks peaks = isPlayable(sound) ? waveforms.of(sound.sound()) : null;
    if (peaks == null) {
      return false;
    }
    double rate = sound.sound().format().sampleRate();
    double start = layout.x(placed.track().seconds(placed.block().start()));
    double samples = rate * (layout.seconds(1) - layout.seconds(0));
    double middle = placed.y() + TimelineLayout.BAR / 2;
    g.setFill(palette.waveform());
    double end = Math.min(right, placed.right() - 1);
    for (double x = Math.max(left, placed.x()); x < end; x++) {
      double from = (x - start) * samples;
      double to = Math.min(from + samples, sound.frames());
      if (to > from) {
        double height =
            peaks.between(sound.start() + from, sound.start() + to) * (TimelineLayout.BAR / 2 - 1);
        g.fillRect(x, middle - height, Math.min(1, end - x), Math.max(0.5, height * 2));
      }
    }
    return true;
  }
}
