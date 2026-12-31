package com.bbrownsound.aafviewer.core.check;

import com.bbrownsound.aafviewer.core.AafObject;
import com.bbrownsound.aafviewer.core.AafProperty;
import com.bbrownsound.aafviewer.core.AafValue;
import com.bbrownsound.aafviewer.core.Auid;
import com.bbrownsound.aafviewer.core.ClassDef;
import com.bbrownsound.aafviewer.core.PropertyDef;
import com.bbrownsound.aafviewer.core.check.Finding.Area;
import com.bbrownsound.aafviewer.core.check.Finding.Place;
import com.bbrownsound.aafviewer.core.check.Finding.Severity;
import com.bbrownsound.aafviewer.core.timeline.MobInfo;
import com.bbrownsound.aafviewer.core.timeline.Values;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Whether the file is in order, whatever it is used for. */
final class FileRules {

  /** The class of an object. It is not stored as a property, although the dictionary lists it. */
  private static final String OBJECT_CLASS = "ObjClass";

  static final List<Rule> ALL =
      List.of(
          rule(
              Severity.PROBLEM,
              "Every part of the file can be read",
              "Parts of the file could not be read",
              "Whatever was in these parts is missing from everything else that is shown here.",
              p -> p.file().problems().stream().map(t -> new Place(null, t)).toList()),
          rule(
              Severity.WARNING,
              "Every object has a class that the file describes",
              "Objects of a kind that the file does not describe",
              "Another application cannot know what these are, and will probably ignore them.",
              FileRules::unknownClasses),
          rule(
              Severity.PROBLEM,
              "Objects have the properties that their class requires",
              "Required information is missing",
              "An application that relies on it may refuse the file or leave the object out.",
              FileRules::missingProperties),
          rule(
              Severity.PROBLEM,
              "Values have the type that the file describes",
              "Values that do not fit their type",
              "These values cannot be understood, so an application may ignore or misread them.",
              FileRules::unreadableValues),
          rule(
              Severity.PROBLEM,
              "References lead to something in the file",
              "References that lead nowhere",
              "The object points at a definition or a track that is not in the file.",
              FileRules::brokenReferences),
          rule(
              Severity.PROBLEM,
              "No two mobs have the same identifier",
              "Mobs that share an identifier",
              "Clips find their source by its identifier, so they may lead to the wrong one.",
              FileRules::repeatedMobs),
          rule(
              Severity.WARNING,
              "Sequences are as long as the parts on them",
              "Sequences whose length does not match their parts",
              "Applications may place what comes after this at different times.",
              FileRules::wrongLengths));

  private FileRules() {}

  private static Rule rule(
      Severity severity,
      String checked,
      String title,
      String why,
      Function<Project, List<Place>> places) {
    return new Rule(Area.FILE, severity, checked, title, why, places);
  }

  private static List<Place> unknownClasses(Project project) {
    return project.objects().stream()
        .filter(o -> o.classDef().isEmpty())
        .map(o -> new Place(o, "Class " + o.classId()))
        .toList();
  }

  private static List<Place> missingProperties(Project project) {
    Map<Auid, List<PropertyDef>> required = new HashMap<>();
    List<Place> places = new ArrayList<>();
    for (AafObject object : project.objects()) {
      ClassDef type = object.classDef().orElse(null);
      if (type == null) {
        continue;
      }
      List<PropertyDef> wanted = required.get(type.id());
      if (wanted == null) {
        wanted = requiredBy(type);
        required.put(type.id(), wanted);
      }
      Set<Integer> present =
          object.properties().stream().map(AafProperty::pid).collect(Collectors.toSet());
      String missing =
          wanted.stream()
              .filter(p -> !present.contains(p.pid()))
              .map(PropertyDef::name)
              .collect(Collectors.joining(", "));
      if (!missing.isEmpty()) {
        places.add(new Place(object, describe(project, object) + " has no " + missing));
      }
    }
    return places;
  }

  private static List<PropertyDef> requiredBy(ClassDef type) {
    List<PropertyDef> required = new ArrayList<>();
    for (ClassDef c = type; c != null; c = c.parent()) {
      c.properties().stream()
          .filter(p -> !p.optional() && !p.name().equals(OBJECT_CLASS))
          .forEach(required::add);
    }
    return required;
  }

  private static List<Place> unreadableValues(Project project) {
    List<Place> places = new ArrayList<>();
    for (AafObject object : project.objects()) {
      for (AafProperty property : object.properties()) {
        if (property.value() instanceof AafValue.RawValue raw) {
          String text = "%s of %s: %s";
          places.add(
              new Place(
                  object,
                  text.formatted(property.name(), describe(project, object), raw.reason())));
        }
      }
    }
    return places;
  }

  private static List<Place> brokenReferences(Project project) {
    List<Place> places = new ArrayList<>();
    for (AafObject object : project.objects()) {
      for (AafProperty property : object.properties()) {
        if (property.value() instanceof AafValue.References references
            && references.targets().stream().anyMatch(r -> r.target() == null)) {
          places.add(new Place(object, describe(project, object) + ": " + property));
        }
      }
      if (object.isA("SourceClip")
          && project.mobs().sourceOf(object).isPresent()
          && project.mobs().sourceSlotOf(object).isEmpty()) {
        String track = object.value("SourceMobSlotID").map(AafValue::toString).orElse("?");
        String source = project.mobs().sourceOf(object).map(MobInfo::name).orElse("");
        places.add(new Place(object, "Track %s of %s".formatted(track, source)));
      }
    }
    return places;
  }

  private static List<Place> repeatedMobs(Project project) {
    Map<Object, AafObject> known = new HashMap<>();
    List<Place> places = new ArrayList<>();
    for (AafObject mob : project.mobs().mobs()) {
      Values.mobId(mob, "MobID")
          .map(id -> known.putIfAbsent(id, mob))
          .ifPresent(first ->
              places.add(
                  new Place(mob, describe(project, mob) + " and " + describe(project, first))));
    }
    return places;
  }

  private static List<Place> wrongLengths(Project project) {
    List<Place> places = new ArrayList<>();
    for (AafObject sequence : project.objects()) {
      long stated = Values.integer(sequence, "Length").orElse(-1);
      if (!sequence.isA("Sequence") || stated < 0) {
        continue;
      }
      long total = 0;
      boolean known = true;
      for (AafObject part : sequence.children("Components")) {
        long length = Values.integer(part, "Length").orElse(-1);
        known &= length >= 0 && !part.isA("Event");
        // A transition overlaps what it joins.
        total += part.isA("Transition") ? -length : length;
      }
      if (known && total != stated) {
        String text = "%s: says %,d, but its parts add up to %,d";
        places.add(new Place(sequence, text.formatted(owner(sequence), stated, total)));
      }
    }
    return places;
  }

  /** An object by class and, when it has one, by name. */
  private static String describe(Project project, AafObject object) {
    String name = project.mobs().name(object);
    return name.equals(object.className()) ? name : object.className() + " \"" + name + '"';
  }

  static String identifier(AafObject mob) {
    return mob.value("MobID").map(AafValue::toString).orElse("without an identifier");
  }

  /** The mob, and its track, that an object is in. */
  static String owner(AafObject object) {
    String track = "";
    for (AafObject o = object; o != null; o = o.parent()) {
      if (o.isA("MobSlot")) {
        String number = o.value("SlotID").map(AafValue::toString).orElse("?");
        track = ", track " + o.text("SlotName").filter(n -> !n.isBlank()).orElse(number);
      } else if (o.isA("Mob")) {
        return MobInfo.name(o) + track;
      }
    }
    return object.className();
  }
}
