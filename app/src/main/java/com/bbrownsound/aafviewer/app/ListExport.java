package com.bbrownsound.aafviewer.app;

import com.bbrownsound.aafviewer.core.AafObject;
import com.bbrownsound.aafviewer.core.report.Csv;
import com.bbrownsound.aafviewer.core.report.HtmlPage;
import com.bbrownsound.aafviewer.core.report.ListTable;
import com.bbrownsound.aafviewer.core.report.TimelineLists;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

/** What can be exported from the open sequence. */
enum ListExport {
  CLIPS("Clips, for a spreadsheet", "clips", "csv"),
  SOURCES("Sources, for a spreadsheet", "sources", "csv"),
  MARKERS("Markers, for a spreadsheet", "markers", "csv"),
  PAGE("All three, as a page to print", "lists", "html");

  private final String label;
  private final String suffix;
  private final String extension;

  ListExport(String label, String suffix, String extension) {
    this.label = label;
    this.suffix = suffix;
    this.extension = extension;
  }

  String extension() {
    return extension;
  }

  /** A name to suggest, without the characters that Windows does not allow. */
  String fileName(String sequence) {
    String safe = sequence.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_");
    return safe + " " + suffix + "." + extension;
  }

  void write(Document document, AafObject mob, Path target) throws IOException {
    save(content(document, mob), target, document);
  }

  /** Writes a file, but never over an AAF or over one of the open files. */
  static void save(byte[] content, Path target, Document... open) throws IOException {
    boolean isAaf = target.toString().toLowerCase(Locale.ROOT).endsWith(".aaf");
    for (Document document : open) {
      isAaf |= Files.exists(target) && Files.isSameFile(target, document.path());
    }
    if (isAaf) {
      throw new IOException("Choose another name. This app does not write over AAF files.");
    }
    Files.write(target, content);
  }

  private byte[] content(Document document, AafObject mob) {
    TimelineLists lists = new TimelineLists(document.timeline(mob), document.mobs());
    return switch (this) {
      case CLIPS -> Csv.bytes(lists.clips());
      case SOURCES -> Csv.bytes(lists.sources());
      case MARKERS -> Csv.bytes(lists.markers());
      case PAGE -> page(document, mob, lists).getBytes(StandardCharsets.UTF_8);
    };
  }

  private static String page(Document document, AafObject mob, TimelineLists lists) {
    HtmlPage page = new HtmlPage(document.name(mob)).paragraph("From " + document.title());
    for (ListTable table : List.of(lists.clips(), lists.sources(), lists.markers())) {
      page.heading(table.name());
      if (table.rows().isEmpty()) {
        page.paragraph("None.");
      } else {
        page.table(table.columns(), table.rows());
      }
    }
    return page.toString();
  }

  @Override
  public String toString() {
    return label;
  }
}
