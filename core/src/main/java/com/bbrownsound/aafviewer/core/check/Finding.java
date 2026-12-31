package com.bbrownsound.aafviewer.core.check;

import com.bbrownsound.aafviewer.core.AafObject;
import java.util.List;

/**
 * One thing a check found, with every place it was found in.
 *
 * @param why one sentence on why it matters
 */
public record Finding(Area area, Severity severity, String title, String why, List<Place> places) {

  /** Validity and handover are separate, because a valid file can still hand over badly. */
  public enum Area {
    FILE("The file itself"),
    HANDOVER("Handing it over");

    private final String title;

    Area(String title) {
      this.title = title;
    }

    public String title() {
      return title;
    }
  }

  /** How much it matters, worst first. */
  public enum Severity {
    /** Something is wrong or missing. */
    PROBLEM("Problem"),
    /** It may be meant, but it often causes trouble. */
    WARNING("Warning"),
    /** Good to know before handing over. */
    NOTE("Note");

    private final String title;

    Severity(String title) {
      this.title = title;
    }

    public String title() {
      return title;
    }
  }

  /**
   * Where something was found.
   *
   * @param object the object concerned, or null when it could not be read
   */
  public record Place(AafObject object, String text) {}
}
