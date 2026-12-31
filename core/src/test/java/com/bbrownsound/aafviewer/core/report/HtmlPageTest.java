package com.bbrownsound.aafviewer.core.report;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class HtmlPageTest {

  @Test
  void textFromAFileCannotBecomeMarkup() {
    String name = "<script>alert('100%s & \"more\"')</script>";
    String page =
        new HtmlPage(name)
            .heading(name)
            .paragraph(name)
            .table(List.of("Name"), List.of(List.of(name)))
            .toString();
    assertFalse(page.contains("<script"));
    String escaped = "&lt;script&gt;alert(&#39;100%s &amp; &quot;more&quot;&#39;)&lt;/script&gt;";
    assertTrue(page.contains("<title>" + escaped + "</title>"), page);
    assertTrue(page.contains("<h2>" + escaped + "</h2>"));
    assertTrue(page.contains("<td>" + escaped + "</td>"));
  }
}
