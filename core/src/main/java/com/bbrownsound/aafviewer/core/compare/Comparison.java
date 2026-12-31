package com.bbrownsound.aafviewer.core.compare;

import com.bbrownsound.aafviewer.core.compare.Change.Kind;
import com.bbrownsound.aafviewer.core.timeline.MobIndex;
import com.bbrownsound.aafviewer.core.timeline.Timeline;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * Compares the clips and transitions of two versions of a sequence. The settings of effects, levels
 * and markers are not compared.
 */
public final class Comparison {

  /** A change that can still get a shift, or turn out to be explained by another. */
  private static final class Draft {
    private final Kind kind;
    private final List<Shot> before;
    private final List<Shot> after;
    private double shift;

    Draft(Kind kind, List<Shot> before, List<Shot> after) {
      this.kind = kind;
      this.before = before;
      this.after = after;
    }

    /** How much longer it makes the track. A transition lies over clips and adds nothing. */
    double lengthAdded() {
      return clips(after) - clips(before);
    }

    private static double clips(List<Shot> shots) {
      return shots.stream().filter(s -> !s.transition()).mapToDouble(Shot::length).sum();
    }

    double time() {
      return (after.isEmpty() ? before : after).getFirst().start();
    }
  }

  /**
   * A place where everything after it starts earlier or later.
   *
   * @param from the last moment before it that has not moved, in the first version
   * @param to the first moment after it that has
   * @param explained whether a change on the same track causes it
   */
  private record Ripple(double from, double to, double shift, Draft draft, boolean explained) {

    boolean sameAs(Ripple other, double tolerance) {
      return Math.abs(shift - other.shift) < tolerance
          && from < other.to + tolerance
          && other.from < to + tolerance;
    }
  }

  private record Pair(Shot before, Shot after, boolean replaced, List<Draft> between) {

    double shift() {
      return after.start() - before.start();
    }

    double tolerance() {
      return before.tolerance(after);
    }

    boolean isTrimmed() {
      return !replaced && !before.sameRange(after);
    }

    boolean isAt(double shift) {
      return Math.abs(shift() - shift) < tolerance();
    }
  }

  private final List<Draft> drafts = new ArrayList<>();
  private final List<Ripple> ripples = new ArrayList<>();
  private final Map<Shot, Draft> elsewhere = new IdentityHashMap<>();

  private Comparison() {}

  /** What changed from one version to the other, in time order. */
  public static List<Change> of(
      Timeline before, MobIndex beforeMobs, Timeline after, MobIndex afterMobs) {
    return of(Line.of(before, beforeMobs), Line.of(after, afterMobs));
  }

  static List<Change> of(List<Line> before, List<Line> after) {
    return new Comparison().compare(before, after);
  }

  private List<Change> compare(List<Line> before, List<Line> after) {
    List<Matcher> matchers = new ArrayList<>();
    for (Line[] pair : pairLines(before, after)) {
      matchers.add(
          new Matcher(
              pair[0] == null ? List.of() : pair[0].shots(),
              pair[1] == null ? List.of() : pair[1].shots()));
    }
    findMovesBetweenTracks(matchers);
    matchers.forEach(this::walk);
    dropRepeatedRipples();
    return drafts.stream()
        .sorted(Comparator.comparingDouble(Draft::time))
        .map(d -> new Change(d.kind, List.copyOf(d.before), List.copyOf(d.after), d.shift))
        .toList();
  }

  /** Pairs lines by name, and then those that are left by how many sources they share. */
  private static List<Line[]> pairLines(List<Line> before, List<Line> after) {
    List<Line[]> pairs = new ArrayList<>();
    Map<String, Line> byKey = new HashMap<>();
    after.forEach(l -> byKey.put(l.key(), l));
    List<Line> left = new ArrayList<>();
    for (Line line : before) {
      Line same = byKey.remove(line.key());
      if (same == null) {
        left.add(line);
      } else {
        pairs.add(new Line[] {line, same});
      }
    }
    List<Line> rest = new ArrayList<>(after.stream().filter(byKey::containsValue).toList());
    for (Line line : left) {
      Set<String> sources = sources(line);
      Line best = null;
      long most = 0;
      for (Line candidate : rest) {
        long shared = sources(candidate).stream().filter(sources::contains).count();
        if (candidate.kind() == line.kind() && shared > most) {
          best = candidate;
          most = shared;
        }
      }
      rest.remove(best);
      pairs.add(new Line[] {line, best});
    }
    rest.forEach(l -> pairs.add(new Line[] {null, l}));
    return pairs;
  }

  private static Set<String> sources(Line line) {
    Set<String> all = new HashSet<>();
    for (Shot shot : line.shots()) {
      if (!shot.transition()) {
        all.add("source " + shot.source());
        all.add("name " + shot.name());
      }
    }
    all.remove("source ");
    all.remove("name ");
    return all;
  }

  /** Finds clips that left one place and turned up in another, also on another track. */
  private void findMovesBetweenTracks(List<Matcher> matchers) {
    List<Function<Shot, String>> keys =
        List.of(s -> Matcher.source(s, Matcher.range(s)), s -> Matcher.name(s, Matcher.range(s)));
    for (Function<Shot, String> key : keys) {
      Map<String, Deque<Shot>> arrived = new HashMap<>();
      for (Matcher m : matchers) {
        for (int j = 0; j < m.after.size(); j++) {
          Shot shot = m.after.get(j);
          String k = key.apply(shot);
          if (k != null && !m.isTaken(j) && !elsewhere.containsKey(shot)) {
            arrived.computeIfAbsent(k, x -> new ArrayDeque<>()).add(shot);
          }
        }
      }
      for (Matcher m : matchers) {
        for (int i = 0; i < m.before.size(); i++) {
          Shot shot = m.before.get(i);
          String k = key.apply(shot);
          Deque<Shot> found = k == null ? null : arrived.get(k);
          if (m.match[i] < 0 && !elsewhere.containsKey(shot) && found != null && !found.isEmpty()) {
            Shot other = found.remove();
            Draft move = new Draft(Kind.MOVED, List.of(shot), List.of(other));
            elsewhere.put(shot, move);
            elsewhere.put(other, move);
            drafts.add(move);
          }
        }
      }
    }
  }

  /** Goes along a line, and tells shots that changed from those that only follow a change. */
  private void walk(Matcher m) {
    List<Pair> pairs = pairs(m);
    double shift = 0;
    double settled = 0;
    List<Draft> carried = new ArrayList<>();
    for (int k = 0; k < pairs.size(); k++) {
      Pair pair = pairs.get(k);
      List<Draft> causes = new ArrayList<>(carried);
      causes.addAll(pair.between());
      carried.clear();
      if (pair.before().transition() && pair.isTrimmed()) {
        // A longer transition starts earlier, which moves nothing else.
        addPair(Kind.TRIMMED, pair);
        carried.addAll(causes);
        continue;
      }
      boolean endStays =
          pair.isTrimmed()
              && Math.abs(pair.after().end() - pair.before().end() - shift) < pair.tolerance();
      if (!pair.isAt(shift) && !endStays) {
        int end = endOfRun(pairs, k);
        if (!pair.isTrimmed() && returnsTo(pairs, end, shift)) {
          // These moved on their own, and what comes after them did not.
          List<Pair> run = pairs.subList(k, end);
          add(
              Kind.MOVED,
              run.stream().map(Pair::before).toList(),
              run.stream().map(Pair::after).toList());
          run.stream().filter(Pair::replaced).forEach(p -> addPair(Kind.REPLACED, p));
          settled = run.getLast().before().end();
          k = end - 1;
          continue;
        }
        double difference = pair.shift() - shift;
        boolean explained = !causes.isEmpty();
        Draft cause = explained ? likeliest(causes, difference) : addPair(Kind.MOVED, pair);
        if (explained || k < pairs.size() - 1) {
          cause.shift += difference;
        }
        ripples.add(new Ripple(settled, pair.before().start(), difference, cause, explained));
        shift = pair.shift();
      }
      if (pair.isTrimmed()) {
        carried.add(addPair(Kind.TRIMMED, pair));
      } else if (pair.replaced()) {
        addPair(Kind.REPLACED, pair);
      }
      settled = pair.before().end();
    }
  }

  /** Of several changes in one place, the one that makes about this much difference. */
  private static Draft likeliest(List<Draft> causes, double difference) {
    return causes.stream()
        .min(Comparator.comparingDouble(d -> Math.abs(d.lengthAdded() - difference)))
        .orElseThrow();
  }

  private Draft addPair(Kind kind, Pair pair) {
    return add(kind, List.of(pair.before()), List.of(pair.after()));
  }

  private Draft add(Kind kind, List<Shot> before, List<Shot> after) {
    Draft draft = new Draft(kind, before, after);
    drafts.add(draft);
    return draft;
  }

  /** The pairs of a line, each with what was added and removed since the one before it. */
  private List<Pair> pairs(Matcher m) {
    List<Pair> pairs = new ArrayList<>();
    List<Draft> between = new ArrayList<>();
    int j = 0;
    for (int i = 0; i <= m.before.size(); i++) {
      boolean atEnd = i == m.before.size();
      if (!atEnd && m.match[i] < 0) {
        between.add(single(Kind.REMOVED, m.before.get(i)));
        continue;
      }
      int to = atEnd ? m.after.size() : m.match[i];
      for (; j < to; j++) {
        between.add(single(Kind.ADDED, m.after.get(j)));
      }
      if (!atEnd) {
        pairs.add(new Pair(m.before.get(i), m.after.get(j), m.replaced[i], between));
        between = new ArrayList<>();
        j++;
      }
    }
    return pairs;
  }

  private Draft single(Kind kind, Shot shot) {
    Draft move = elsewhere.get(shot);
    if (move != null) {
      return move;
    }
    return kind == Kind.ADDED
        ? add(kind, List.of(), List.of(shot))
        : add(kind, List.of(shot), List.of());
  }

  /** The first pair after a start that has another shift, or that follows another change. */
  private static int endOfRun(List<Pair> pairs, int start) {
    double shift = pairs.get(start).shift();
    int end = start + 1;
    while (end < pairs.size()
        && pairs.get(end).isAt(shift)
        && !pairs.get(end).isTrimmed()
        && pairs.get(end).between().isEmpty()) {
      end++;
    }
    return end;
  }

  private static boolean returnsTo(List<Pair> pairs, int end, double shift) {
    return end < pairs.size() && pairs.get(end).isAt(shift) && pairs.get(end).between().isEmpty();
  }

  /**
   * An insertion on one track often leaves a gap on the others, which moves everything there too.
   * That is one change, not one for every track.
   */
  private void dropRepeatedRipples() {
    List<Ripple> kept = new ArrayList<>(ripples.stream().filter(Ripple::explained).toList());
    for (Ripple ripple : ripples) {
      if (ripple.explained()) {
        continue;
      }
      double tolerance =
          ripple.draft().before.getFirst().tolerance(ripple.draft().after.getFirst());
      if (kept.stream().anyMatch(k -> k.sameAs(ripple, tolerance))) {
        drafts.remove(ripple.draft());
      } else {
        kept.add(ripple);
      }
    }
  }
}
