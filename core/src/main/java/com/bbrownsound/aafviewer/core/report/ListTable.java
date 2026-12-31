package com.bbrownsound.aafviewer.core.report;

import java.util.List;

/**
 * A list to export.
 *
 * @param rows each with a cell for every column
 */
public record ListTable(String name, List<String> columns, List<List<String>> rows) {

  /** Makes a copy, so that the table cannot change. */
  public ListTable {
    columns = List.copyOf(columns);
    rows = rows.stream().map(List::copyOf).toList();
  }
}
