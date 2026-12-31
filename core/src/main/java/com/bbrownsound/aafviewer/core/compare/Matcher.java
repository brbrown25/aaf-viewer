package com.bbrownsound.aafviewer.core.compare;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiPredicate;
import java.util.function.Function;

/**
 * Pairs the shots of a line with those of the same line in another version, without changing their
 * order. The surest pairs come first, and the others have to fit between them.
 */
final class Matcher {

  /** How many equal shots to consider for one. A loop can repeat a clip thousands of times. */
  private static final int MOST = 32;

  final List<Shot> before;
  final List<Shot> after;

  /** For every shot before, the index of the one after, or -1. */
  final int[] match;

  /** Whether the pair has other material in the same place. */
  final boolean[] replaced;

  private final boolean[] taken;

  Matcher(List<Shot> before, List<Shot> after) {
    this.before = before;
    this.after = after;
    match = new int[before.size()];
    Arrays.fill(match, -1);
    replaced = new boolean[before.size()];
    taken = new boolean[after.size()];
    pass(s -> source(s, range(s)), Shot::sameRange);
    pass(s -> name(s, range(s)), Shot::sameRange);
    pass(s -> source(s, ""), Shot::overlaps);
    pass(s -> name(s, ""), Shot::overlaps);
    pass(s -> s.transition() ? s.name() : null, Shot::sameRange);
    pass(s -> s.transition() ? s.name() : null, (a, b) -> true);
    replacements();
  }

  static String source(Shot shot, String range) {
    return shot.transition() || shot.source().isEmpty() ? null : shot.source() + range;
  }

  static String name(Shot shot, String range) {
    return shot.transition() || shot.name().isEmpty() ? null : shot.name() + range;
  }

  /** The stretch of the source in milliseconds. Shots that are this near are checked exactly. */
  static String range(Shot shot) {
    // Many times are a whole or a half millisecond, which must not be on the edge of a step.
    return "|"
        + (long) Math.floor(shot.sourceStart() * 1000 + 0.317)
        + "|"
        + (long) Math.floor(shot.length() * 1000 + 0.317);
  }

  private void pass(Function<Shot, String> key, BiPredicate<Shot, Shot> accepts) {
    int from = 0;
    int afterFrom = 0;
    for (int i = 0; i <= before.size(); i++) {
      if (i == before.size() || match[i] >= 0) {
        int afterTo = i == before.size() ? after.size() : match[i];
        align(from, i, afterFrom, afterTo, key, accepts);
        from = i + 1;
        afterFrom = afterTo + 1;
      }
    }
  }

  private record Pair(int before, int after, Pair previous) {}

  /** Finds the longest run of pairs that are in the same order in both versions. */
  private void align(
      int from,
      int to,
      int afterFrom,
      int afterTo,
      Function<Shot, String> key,
      BiPredicate<Shot, Shot> accepts) {
    if (from >= to || afterFrom >= afterTo) {
      return;
    }
    Map<String, List<Integer>> byKey = new HashMap<>();
    for (int j = afterFrom; j < afterTo; j++) {
      String k = key.apply(after.get(j));
      if (k != null && !taken[j]) {
        byKey.computeIfAbsent(k, x -> new ArrayList<>()).add(j);
      }
    }
    Map<String, Integer> ranks = new HashMap<>();
    List<Pair> tails = new ArrayList<>();
    for (int i = from; i < to; i++) {
      Shot shot = before.get(i);
      String k = key.apply(shot);
      if (k == null || match[i] >= 0) {
        continue;
      }
      int rank = ranks.merge(k, 1, Integer::sum) - 1;
      List<Integer> found =
          byKey.getOrDefault(k, List.of()).stream()
              .filter(j -> accepts.test(shot, after.get(j)))
              .toList();
      if (found.size() > MOST) {
        int first = Math.clamp(rank - MOST / 2, 0, found.size() - MOST);
        found = found.subList(first, first + MOST);
      }
      // From high to low, so that one shot cannot follow itself.
      for (int j : found.reversed()) {
        int length = lengthBefore(tails, j);
        Pair pair = new Pair(i, j, length == 0 ? null : tails.get(length - 1));
        if (length == tails.size()) {
          tails.add(pair);
        } else {
          tails.set(length, pair);
        }
      }
    }
    for (Pair p = tails.isEmpty() ? null : tails.getLast(); p != null; p = p.previous()) {
      pair(p.before(), p.after());
    }
  }

  private static int lengthBefore(List<Pair> tails, int after) {
    int low = 0;
    int high = tails.size();
    while (low < high) {
      int middle = (low + high) / 2;
      if (tails.get(middle).after() < after) {
        low = middle + 1;
      } else {
        high = middle;
      }
    }
    return low;
  }

  private void pair(int i, int j) {
    match[i] = j;
    taken[j] = true;
  }

  boolean isTaken(int j) {
    return taken[j];
  }

  /** Pairs what is left when it has the same length and place between the shots around it. */
  private void replacements() {
    double shift = 0;
    int next = 0;
    for (int i = 0; i < before.size(); i++) {
      Shot shot = before.get(i);
      if (match[i] >= 0) {
        Shot other = after.get(match[i]);
        shift = other.end() - shot.end();
        next = match[i] + 1;
        continue;
      }
      for (int j = next; j < after.size() && !taken[j]; j++) {
        Shot other = after.get(j);
        double tolerance = shot.tolerance(other);
        if (other.start() > shot.start() + shift + tolerance) {
          break;
        }
        if (shot.transition() == other.transition()
            && Math.abs(other.start() - shot.start() - shift) < tolerance
            && Math.abs(other.length() - shot.length()) < tolerance) {
          pair(i, j);
          replaced[i] = true;
          next = j + 1;
          break;
        }
      }
    }
  }
}
