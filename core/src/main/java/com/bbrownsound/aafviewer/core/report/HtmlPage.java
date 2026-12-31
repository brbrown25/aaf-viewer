package com.bbrownsound.aafviewer.core.report;

import java.util.List;

/**
 * Builds a page that stands on its own in one file, to print or send. All text is escaped, because
 * most of it comes from a file that somebody else made.
 */
public final class HtmlPage {

  private static final String HEAD =
      """
      <!DOCTYPE html>
      <html lang="en">
      <head>
      <meta charset="utf-8">
      <meta http-equiv="Content-Security-Policy" \
      content="default-src 'none'; style-src 'unsafe-inline'">
      <meta name="viewport" content="width=device-width, initial-scale=1">
      """;

  private static final String STYLE =
      """
      body { font: 14px/1.45 system-ui, sans-serif; color: #1f2430; margin: 2rem auto; \
      max-width: 60rem; padding: 0 1rem; }
      h1 { font-size: 1.5rem; } h2 { font-size: 1.15rem; margin-top: 2rem; }
      table { border-collapse: collapse; width: 100%; }
      th, td { text-align: left; vertical-align: top; padding: .3rem .6rem; \
      border-bottom: 1px solid #d5d9e0; overflow-wrap: anywhere; }
      thead { display: table-header-group; } tr { break-inside: avoid; }
      @media print { body { margin: 0; max-width: none; } }
      """;

  private final StringBuilder body = new StringBuilder();
  private final String title;

  /** Starts a page with a title, which is also its main heading. */
  public HtmlPage(String title) {
    this.title = title;
    element("h1", title);
  }

  public HtmlPage heading(String text) {
    return element("h2", text);
  }

  public HtmlPage paragraph(String text) {
    return element("p", text);
  }

  /** Adds a table. Every row has a cell for each column. */
  public HtmlPage table(List<String> columns, List<List<String>> rows) {
    body.append("<table>\n<thead>");
    row("th", columns);
    body.append("</thead>\n<tbody>\n");
    rows.forEach(r -> row("td", r));
    body.append("</tbody>\n</table>\n");
    return this;
  }

  private void row(String cell, List<String> texts) {
    body.append("<tr>");
    for (String text : texts) {
      body.append('<').append(cell).append('>').append(escape(text));
      body.append("</").append(cell).append('>');
    }
    body.append("</tr>\n");
  }

  private HtmlPage element(String name, String text) {
    body.append('<').append(name).append('>').append(escape(text));
    body.append("</").append(name).append(">\n");
    return this;
  }

  static String escape(String text) {
    return text.replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&#39;");
  }

  /** The whole page. It loads nothing from anywhere else. */
  @Override
  public String toString() {
    return HEAD
        + ("<title>" + escape(title) + "</title>\n<style>\n" + STYLE + "</style>\n</head>\n")
        + ("<body>\n" + body + "</body>\n</html>\n");
  }
}
