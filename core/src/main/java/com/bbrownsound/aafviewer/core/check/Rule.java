package com.bbrownsound.aafviewer.core.check;

import com.bbrownsound.aafviewer.core.check.Finding.Area;
import com.bbrownsound.aafviewer.core.check.Finding.Place;
import com.bbrownsound.aafviewer.core.check.Finding.Severity;
import java.util.List;
import java.util.function.Function;

/**
 * One check.
 *
 * @param checked what it looks at, for the list of what was checked
 * @param title what to say when there are places
 * @param places where the rule is broken, empty when all is well
 */
record Rule(
    Area area,
    Severity severity,
    String checked,
    String title,
    String why,
    Function<Project, List<Place>> places) {}
