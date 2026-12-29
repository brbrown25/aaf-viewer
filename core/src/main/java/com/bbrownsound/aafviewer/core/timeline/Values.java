package com.bbrownsound.aafviewer.core.timeline;

import com.bbrownsound.aafviewer.core.AafObject;
import com.bbrownsound.aafviewer.core.AafValue;
import com.bbrownsound.aafviewer.core.MobId;
import java.util.Optional;
import java.util.OptionalLong;

/** Short ways to read the property values that a timeline needs. */
final class Values {

  private Values() {}

  static OptionalLong integer(AafObject object, String property) {
    return object.value(property).orElse(null) instanceof AafValue.IntegerValue i
        ? OptionalLong.of(i.value())
        : OptionalLong.empty();
  }

  static Optional<MobId> mobId(AafObject object, String property) {
    return object.value(property).orElse(null) instanceof AafValue.MobIdValue id
        ? Optional.of(id.id())
        : Optional.empty();
  }

  /** The length of a component. Files use a missing or negative length for "not known". */
  static long length(AafObject component) {
    return Math.max(0, integer(component, "Length").orElse(0));
  }

  static AafObject firstChild(AafObject object, String property) {
    return object.children(property).stream().findFirst().orElse(null);
  }

  /** The name of the definition a property points at, such as a data kind or an effect. */
  static Optional<String> definitionName(AafObject object, String property) {
    return object.value(property).orElse(null) instanceof AafValue.References references
        ? references.targets().stream()
            .findFirst()
            .map(r -> r.target() == null ? r.key() : r.target().text("Name").orElse(r.key()))
        : Optional.empty();
  }

  /** The name of an effect. Applications disagree about what the property is called. */
  static String effectName(AafObject operationGroup) {
    return definitionName(operationGroup, "OperationDefinition")
        .or(() -> definitionName(operationGroup, "Operation"))
        .orElse("Effect");
  }
}
