package com.bbrownsound.aafviewer.app;

import com.bbrownsound.aafviewer.core.compare.Change;
import com.bbrownsound.aafviewer.core.compare.Shot;
import com.bbrownsound.aafviewer.core.report.ListTable;
import com.bbrownsound.aafviewer.core.timeline.Clock;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import javafx.scene.paint.Color;

/** Says in words what changed between two versions of a sequence. */
record Changes(List<Change> all, Clock before, Clock after) {

  static String name(Change.Kind kind) {
    return switch (kind) {
      case ADDED -> "Added";
      case REMOVED -> "Removed";
      case MOVED -> "Moved";
      case TRIMMED -> "Trimmed";
      case REPLACED -> "Replaced";
    };
  }

  static TimelineView.Mark mark(Change.Kind kind) {
    return switch (kind) {
      case ADDED -> new TimelineView.Mark(Color.web("#2b8a3e"), "+");
      case REMOVED -> new TimelineView.Mark(Color.web("#e03131"), "−");
      case MOVED -> new TimelineView.Mark(Color.web("#1c7ed6"), "↔");
      case TRIMMED -> new TimelineView.Mark(Color.web("#c2570c"), "|");
      case REPLACED -> new TimelineView.Mark(Color.web("#9c36b5"), "≠");
    };
  }

  /** How many changes there are of each kind. */
  String summary() {
    if (all.isEmpty()) {
      return "No clip or transition has changed.";
    }
    String kinds =
        all.stream()
            .collect(Collectors.groupingBy(Change::kind, Collectors.counting()))
            .entrySet()
            .stream()
            .sorted(Map.Entry.comparingByKey())
            .map(e -> e.getValue() + " " + name(e.getKey()).toLowerCase(Locale.ROOT))
            .collect(Collectors.joining(", "));
    return (all.size() == 1 ? "1 change: " : all.size() + " changes: ") + kinds;
  }

  static String track(Change change) {
    return change.main().track();
  }

  static String clip(Change change) {
    String name = clipName(change.main());
    int more = Math.max(change.before().size(), change.after().size()) - 1;
    return more == 0 ? name : name + " and " + more + " more";
  }

  private static String clipName(Shot shot) {
    return shot.name().isEmpty() ? "(no name)" : shot.name();
  }

  String timeBefore(Change change) {
    return time(change.before(), before);
  }

  String timeAfter(Change change) {
    return time(change.after(), after);
  }

  private static String time(List<Shot> shots, Clock clock) {
    return shots.isEmpty() ? "" : clock.at(shots.getFirst().start());
  }

  /** What a person would want to know about a change. */
  static String describe(Change change) {
    String what =
        switch (change.kind()) {
          case ADDED, REMOVED -> "%.2f s long".formatted(change.main().length());
          case MOVED -> moved(change.before().getFirst(), change.after().getFirst());
          case TRIMMED -> trimmed(change.before().getFirst(), change.after().getFirst());
          case REPLACED -> "Was " + clipName(change.before().getFirst());
        };
    if (Math.abs(change.shift()) < 0.0005) {
      return what;
    }
    return what + ". Everything after it on the track starts " + later(change.shift());
  }

  private static String moved(Shot before, Shot after) {
    String time =
        Math.abs(after.start() - before.start()) < 0.0005
            ? "At the same time"
            : "Starts " + later(after.start() - before.start());
    return before.track().equals(after.track()) ? time : "From " + before.track() + ". " + time;
  }

  private static String trimmed(Shot before, Shot after) {
    double head = after.sourceStart() - before.sourceStart();
    double tail = head + after.length() - before.length();
    if (before.transition()) {
      return "%.2f s long, was %.2f s".formatted(after.length(), before.length());
    }
    String start = Math.abs(head) < 0.0005 ? "" : "Its start in the source is " + later(head);
    String end = Math.abs(tail) < 0.0005 ? "" : "Its end in the source is " + later(tail);
    return start.isEmpty() || end.isEmpty() ? start + end : start + ". " + end;
  }

  private static String later(double seconds) {
    return "%.2f s %s".formatted(Math.abs(seconds), seconds < 0 ? "earlier" : "later");
  }

  /** The list for a spreadsheet. */
  ListTable table() {
    return new ListTable(
        "Changes",
        List.of(
            "Change",
            "Track",
            "Clip",
            "Before",
            "After",
            "Length before (s)",
            "Length after (s)",
            "Shift of what follows (s)",
            "Details"),
        all.stream().map(this::row).toList());
  }

  private List<String> row(Change c) {
    return List.of(
        name(c.kind()),
        track(c),
        clip(c),
        timeBefore(c),
        timeAfter(c),
        length(c.before()),
        length(c.after()),
        number(c.shift()),
        describe(c));
  }

  private static String length(List<Shot> shots) {
    return shots.isEmpty() ? "" : number(shots.getFirst().length());
  }

  private static String number(double seconds) {
    return String.format(Locale.ROOT, "%.3f", Math.abs(seconds) < 0.0005 ? 0 : seconds);
  }
}
