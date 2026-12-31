package com.bbrownsound.aafviewer.core.audio;

/**
 * The sound that a clip uses.
 *
 * @param format the format in words, or empty when it is not known
 * @param problem why it cannot be played, or empty
 * @param sound the media, or null unless it can be played
 * @param start the first sample that the clip uses
 * @param frames how many samples the clip uses, as far as the media has them
 */
public record ClipSound(
    State state, String format, String problem, Sound sound, long start, long frames) {

  /** Whether the sound can be played. */
  public enum State {
    PLAYABLE,
    /** The sound is in the file, but the app cannot play it. */
    UNPLAYABLE,
    /** The file only says where the sound is. */
    LINKED
  }

  static ClipSound linked(String format) {
    return new ClipSound(State.LINKED, format, "", null, 0, 0);
  }

  static ClipSound unplayable(String format, String problem) {
    return new ClipSound(State.UNPLAYABLE, format, problem, null, 0, 0);
  }

  public boolean isPlayable() {
    return state == State.PLAYABLE;
  }

  /** What the sound is and whether it can be played, for a person to read. */
  public String describe() {
    String kind = format.isEmpty() ? "" : ": " + format;
    return switch (state) {
      case PLAYABLE -> "Included sound" + kind + ". You can play it here.";
      case UNPLAYABLE ->
          "Included sound" + kind + ". It cannot be played here, because " + problem + ".";
      case LINKED ->
          "Linked sound" + kind + ". It is not included in this file, so it cannot be played here.";
    };
  }
}
