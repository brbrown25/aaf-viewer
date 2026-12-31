package com.bbrownsound.aafviewer.app;

import com.bbrownsound.aafviewer.app.Lesson.Condition;
import com.bbrownsound.aafviewer.core.AafObject;
import com.bbrownsound.aafviewer.core.timeline.MobInfo;

/**
 * What the window shows at a moment, as far as lessons care.
 *
 * @param document the open file, or null
 * @param tab the name of the tab in front
 * @param selected the selected object, or null
 * @param layout the timeline, or null
 * @param finding the title of the finding that is selected in the check, or empty
 */
record LessonState(
    Document document, String tab, AafObject selected, TimelineLayout layout, String finding) {

  /** Whether a condition is met. An answer never is, because the lesson itself asks for it. */
  boolean meets(Condition condition) {
    if (document == null) {
      return false;
    }
    String what = condition.what();
    return switch (condition.kind()) {
      case TAB -> what.equalsIgnoreCase(tab);
      case SELECT -> isSelected(what, condition.name());
      case OPEN -> layout != null && isOpen(what);
      case FINDING -> what.equalsIgnoreCase(finding);
      case ANSWER -> false;
    };
  }

  /** The kind is an AAF class, or what the window calls a mob, such as "Master clip". */
  private boolean isSelected(String kind, String name) {
    if (selected == null) {
      return false;
    }
    boolean isKind =
        selected.isA(kind) || selected.isA("Mob") && MobInfo.role(selected).equalsIgnoreCase(kind);
    return isKind && (name.isEmpty() || name.equalsIgnoreCase(document.name(selected)));
  }

  private boolean isOpen(String name) {
    return layout.blocks().stream()
            .anyMatch(p -> p.detailsHeight() > 0 && name.equalsIgnoreCase(p.block().label()))
        || layout.rows().stream()
            .filter(r -> !r.folded())
            .anyMatch(r ->
                name.equalsIgnoreCase(
                    r.track() == null ? TimelineView.groupName(r.group()) : r.track().name()));
  }
}
