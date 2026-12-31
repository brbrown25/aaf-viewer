package com.bbrownsound.aafviewer.app;

import java.util.List;

/**
 * A guided exercise.
 *
 * @param usesSample whether it is about the sample project, which is then opened first
 */
record Lesson(String title, String goal, boolean usesSample, List<Step> steps) {

  /**
   * One thing to do or to answer.
   *
   * @param hint what to show when someone asks for help, or empty
   * @param done what has to be the case, or null for a step that is only for reading
   * @param after what to explain once it is done, or empty
   * @param choices the answers to pick from, or empty when the step is not a question
   */
  record Step(String text, String hint, Condition done, String after, List<String> choices) {}

  /** What a step can wait for. */
  enum Kind {
    /** A tab is in front. */
    TAB,
    /** An object of some kind, and perhaps with some name, is selected. */
    SELECT,
    /** A block, track or group of tracks is open on the timeline. */
    OPEN,
    /** A finding, or a place in it, is selected in the check. */
    FINDING,
    /** The right answer is picked. */
    ANSWER
  }

  /**
   * What has to be the case for a step to be done.
   *
   * @param what a tab, a kind of object, a name on the timeline, a finding or an answer
   * @param name the name of the object to select, or empty for any
   */
  record Condition(Kind kind, String what, String name) {}
}
