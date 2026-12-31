package com.bbrownsound.aafviewer.core.check;

import com.bbrownsound.aafviewer.core.AafFile;
import com.bbrownsound.aafviewer.core.check.Finding.Area;
import com.bbrownsound.aafviewer.core.timeline.MobIndex;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/**
 * What the checks found in a file. Finding nothing does not mean that a file will work somewhere.
 *
 * @param findings worst first, with those about the file itself before those about handing it over
 */
public record Check(List<Finding> findings) {

  private static final List<Rule> RULES =
      Stream.concat(FileRules.ALL.stream(), HandoverRules.ALL.stream()).toList();

  /** Runs every check. */
  public static Check of(AafFile file, MobIndex mobs) {
    Project project = new Project(file, mobs);
    List<Finding> findings = new ArrayList<>();
    for (Rule rule : RULES) {
      List<Finding.Place> places = rule.places().apply(project);
      if (!places.isEmpty()) {
        findings.add(new Finding(rule.area(), rule.severity(), rule.title(), rule.why(), places));
      }
    }
    findings.sort(Comparator.comparing(Finding::area).thenComparing(Finding::severity));
    return new Check(List.copyOf(findings));
  }

  public List<Finding> findings(Area area) {
    return findings.stream().filter(f -> f.area() == area).toList();
  }

  /** What is looked at, in a few words for each check. */
  public static List<String> checked(Area area) {
    return RULES.stream().filter(r -> r.area() == area).map(Rule::checked).toList();
  }

  /** What people might expect to be checked, and is not. */
  public static List<String> notChecked() {
    return List.of(
        "Whether a given application can open the file",
        "Whether media that is not included exists, or can be found",
        "Whether media plays, or is the right material",
        "Every rule of the AAF specification");
  }

  /** A line that sums up one area, without promising anything. */
  public String summary(Area area) {
    List<Finding> found = findings(area);
    if (found.isEmpty()) {
      return "Nothing found by these checks";
    }
    List<String> parts = new ArrayList<>();
    for (Finding.Severity severity : Finding.Severity.values()) {
      long count = found.stream().filter(f -> f.severity() == severity).count();
      if (count > 0) {
        String name = severity.title().toLowerCase(Locale.ROOT);
        parts.add("%d %s%s".formatted(count, name, count == 1 ? "" : "s"));
      }
    }
    return String.join(", ", parts);
  }
}
