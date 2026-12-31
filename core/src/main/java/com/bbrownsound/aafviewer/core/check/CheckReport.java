package com.bbrownsound.aafviewer.core.check;

import com.bbrownsound.aafviewer.core.AafFile;
import com.bbrownsound.aafviewer.core.AafObject;
import com.bbrownsound.aafviewer.core.check.Finding.Area;
import com.bbrownsound.aafviewer.core.check.Finding.Place;
import com.bbrownsound.aafviewer.core.report.HtmlPage;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Writes what the checks found as a page to print or send. */
public final class CheckReport {

  private static final DateTimeFormatter DATE =
      DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(Locale.UK);

  private CheckReport() {}

  /**
   * Makes the page.
   *
   * @param name what to call the file
   */
  public static String html(Check check, AafFile file, String name, LocalDate date) {
    HtmlPage page =
        new HtmlPage("Check of " + name)
            .table(
                List.of("File", "Written by", "Checked on"),
                List.of(List.of(name, application(file), DATE.format(date))));
    for (Area area : Area.values()) {
      page.heading(area.title() + ": " + check.summary(area));
      for (Finding finding : check.findings(area)) {
        String title = "%s: %s".formatted(finding.severity().title(), finding.title());
        page.paragraph(title + ". " + finding.why());
        page.table(
            List.of("Where (%,d)".formatted(finding.places().size())),
            finding.places().stream().map(Place::text).map(List::of).toList());
      }
    }
    page.heading("What was checked");
    page.table(
        List.of("Checks"),
        Stream.of(Area.values()).flatMap(a -> Check.checked(a).stream()).map(List::of).toList());
    page.heading("What was not checked");
    page.table(List.of("Not covered"), Check.notChecked().stream().map(List::of).toList());
    page.paragraph(
        "A file with no findings can still fail in another application. Test the import before you"
            + " rely on it.");
    return page.toString();
  }

  /** The application that saved the file last, as the file itself says. */
  public static String application(AafFile file) {
    List<AafObject> all = file.header().children("IdentificationList");
    if (all.isEmpty()) {
      return "Not stated";
    }
    AafObject last = all.getLast();
    String text =
        Stream.of("CompanyName", "ProductName", "ProductVersionString")
            .flatMap(p -> last.text(p).stream())
            // The AAF toolkit writes this when an application does not give its version.
            .map(t -> t.replace("Unknown version", "").strip())
            .filter(t -> !t.isEmpty())
            .collect(Collectors.joining(" "));
    return text.isEmpty() ? "Not stated" : text;
  }
}
