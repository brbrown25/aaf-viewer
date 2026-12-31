package com.bbrownsound.aafviewer.core.check;

import com.bbrownsound.aafviewer.core.AafObject;
import com.bbrownsound.aafviewer.core.AafValue;
import com.bbrownsound.aafviewer.core.MobId;
import com.bbrownsound.aafviewer.core.check.Finding.Area;
import com.bbrownsound.aafviewer.core.check.Finding.Place;
import com.bbrownsound.aafviewer.core.check.Finding.Severity;
import com.bbrownsound.aafviewer.core.check.Project.Clip;
import com.bbrownsound.aafviewer.core.timeline.EditRate;
import com.bbrownsound.aafviewer.core.timeline.MobInfo;
import com.bbrownsound.aafviewer.core.timeline.SourceChain;
import com.bbrownsound.aafviewer.core.timeline.Values;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** What often goes wrong when a file moves to another application or another person. */
final class HandoverRules {

  /** A clip with less spare material than this, on either side, counts as having short handles. */
  static final double SHORT_HANDLE_SECONDS = 1;

  static final List<Rule> ALL =
      List.of(
          rule(
              Severity.PROBLEM,
              "The sources of clips are described in the file",
              "Sources that are not in the file",
              "Nothing in the file says what these clips are made of, so they will probably be"
                  + " empty.",
              HandoverRules::missingSources),
          rule(
              Severity.WARNING,
              "Media is included in the file",
              "Media that is not included",
              "The receiver needs these files as well, and has to be able to find them.",
              HandoverRules::linkedMedia),
          rule(
              Severity.WARNING,
              "All picture has the same frame rate",
              "Different frame rates",
              "Material at another rate has to be converted, which can shift cuts or sync.",
              HandoverRules::frameRates),
          rule(
              Severity.WARNING,
              "All sound has the same sample rate",
              "Different sample rates",
              "Sound at another rate has to be converted, or it plays at the wrong speed.",
              HandoverRules::sampleRates),
          rule(
              Severity.NOTE,
              "Clips have at least %s of spare material on each side".formatted(shortHandle()),
              "Clips with handles shorter than " + shortHandle(),
              "Without spare material around a clip, nobody can extend it or add a longer fade.",
              HandoverRules::shortHandles),
          rule(
              Severity.NOTE,
              "Which effects are used",
              "Effects are used",
              "Effects often do not carry over to another application, so check these after"
                  + " importing.",
              HandoverRules::effects),
          rule(
              Severity.NOTE,
              "Sequences and master clips have names",
              "Clips or sequences without a name",
              "The receiver cannot tell these apart in a list.",
              HandoverRules::unnamed),
          rule(
              Severity.WARNING,
              "The main sequence has a timecode track",
              "The main sequence has no timecode",
              "Without a start timecode it is hard to line up with other versions or with notes.",
              HandoverRules::noTimecode),
          rule(
              Severity.NOTE,
              "Clips lead back to a source timecode",
              "Clips without a source timecode",
              "Timecode is the usual way to find the same material in the original recording.",
              HandoverRules::noSourceTimecode));

  private HandoverRules() {}

  private static Rule rule(
      Severity severity,
      String checked,
      String title,
      String why,
      Function<Project, List<Place>> places) {
    return new Rule(Area.HANDOVER, severity, checked, title, why, places);
  }

  private static String shortHandle() {
    return seconds(SHORT_HANDLE_SECONDS) + (SHORT_HANDLE_SECONDS == 1 ? " second" : " seconds");
  }

  private static String seconds(double seconds) {
    return seconds == Math.rint(seconds)
        ? Long.toString((long) seconds)
        : String.format(Locale.ROOT, "%.2f", seconds);
  }

  private static List<Place> missingSources(Project project) {
    Map<MobId, List<AafObject>> missing = new LinkedHashMap<>();
    for (AafObject object : project.objects()) {
      if (object.isA("SourceClip") && project.mobs().sourceOf(object).isEmpty()) {
        Values.mobId(object, "SourceID")
            .filter(id -> !id.isZero())
            .ifPresent(id -> missing.computeIfAbsent(id, k -> new ArrayList<>()).add(object));
      }
    }
    return missing.values().stream()
        .map(uses ->
            new Place(
                uses.getFirst(),
                "Used in " + FileRules.owner(uses.getFirst()) + times(uses.size())))
        .toList();
  }

  private static String times(int count) {
    return count == 1 ? "" : " (%,d times)".formatted(count);
  }

  /** One place for each text, which leads to the first object it is about. */
  private static List<Place> repeated(Map<String, List<AafObject>> objects) {
    return objects.entrySet().stream()
        .map(e -> new Place(e.getValue().getFirst(), e.getKey() + times(e.getValue().size())))
        .toList();
  }

  private static List<Place> linkedMedia(Project project) {
    Set<MobId> included =
        project.file().header().children("Content").stream()
            .flatMap(c -> c.children("EssenceData").stream())
            .flatMap(e -> Values.mobId(e, "MobID").stream())
            .collect(Collectors.toSet());
    // Every channel of a sound file can have its own entry, which is one file to send.
    Map<String, List<AafObject>> files = new LinkedHashMap<>();
    project.mobs().mobs().stream()
        .filter(m -> descriptor(m).filter(d -> d.isA("FileDescriptor")).isPresent())
        .filter(m -> Values.mobId(m, "MobID").map(id -> !included.contains(id)).orElse(true))
        .forEach(m ->
            files.computeIfAbsent(MobInfo.name(m) + location(m), k -> new ArrayList<>()).add(m));
    return repeated(files);
  }

  private static Optional<AafObject> descriptor(AafObject mob) {
    return Optional.ofNullable(Values.firstChild(mob, "EssenceDescription"));
  }

  private static String location(AafObject mob) {
    return descriptor(mob)
        .flatMap(d -> d.children("Locator").stream().findFirst())
        .flatMap(l -> l.text("URLString").or(() -> l.text("Name")))
        .filter(l -> !l.isBlank())
        .map(l -> ", expected at " + l)
        .orElse(", and the file does not say where it is");
  }

  private static List<Place> frameRates(Project project) {
    Map<String, AafObject> examples = new LinkedHashMap<>();
    Stream<AafObject> files =
        project.mobs().mobs().stream()
            .filter(m -> descriptor(m).filter(d -> d.isA("FileDescriptor")).isPresent());
    Stream.concat(project.sequences().stream(), files)
        .flatMap(m -> m.children("Slots").stream())
        .filter(HandoverRules::isPicture)
        .filter(s -> s.value("EditRate").isPresent())
        .forEach(s -> examples.putIfAbsent(EditRate.of(s) + " frames a second", s));
    return whenMixed(examples);
  }

  private static boolean isPicture(AafObject slot) {
    AafObject segment = Values.firstChild(slot, "Segment");
    return slot.isA("TimelineMobSlot")
        && segment != null
        && Values.definitionName(segment, "DataDefinition")
            .filter(n -> n.contains("Picture"))
            .isPresent();
  }

  private static List<Place> sampleRates(Project project) {
    Map<String, AafObject> examples = new LinkedHashMap<>();
    for (AafObject mob : project.mobs().mobs()) {
      descriptor(mob)
          .flatMap(HandoverRules::sampleRate)
          .ifPresent(rate -> examples.putIfAbsent(rate + " samples a second", mob));
    }
    return whenMixed(examples);
  }

  private static Optional<String> sampleRate(AafObject descriptor) {
    boolean wave = descriptor.isA("WAVEDescriptor") || descriptor.isA("AIFCDescriptor");
    return descriptor
        .value("AudioSamplingRate")
        .or(() -> wave ? descriptor.value("SampleRate") : Optional.empty())
        .filter(AafValue.RationalValue.class::isInstance)
        .map(v -> ((AafValue.RationalValue) v).toDouble())
        .filter(r -> r > 0)
        .map(r -> String.format(Locale.ROOT, "%,.0f", r));
  }

  private static List<Place> whenMixed(Map<String, AafObject> examples) {
    return examples.size() < 2
        ? List.of()
        : examples.entrySet().stream()
            .map(e -> new Place(e.getValue(), e.getKey() + ", as in " + name(e.getValue())))
            .toList();
  }

  private static String name(AafObject object) {
    return object.isA("Mob") ? MobInfo.name(object) : FileRules.owner(object);
  }

  private static List<Place> shortHandles(Project project) {
    List<Place> places = new ArrayList<>();
    for (Clip clip : project.clips()) {
      AafObject slot = project.mobs().sourceSlotOf(clip.object()).orElse(null);
      AafObject source = project.mobs().sourceOf(clip.object()).orElse(null);
      AafObject segment = slot == null ? null : Values.firstChild(slot, "Segment");
      if (segment == null || source.isA("CompositionMob")) {
        continue;
      }
      double available = EditRate.of(slot).seconds(Values.length(segment));
      double start = clip.rate().seconds(Values.integer(clip.object(), "StartTime").orElse(0));
      double used = clip.rate().seconds(Values.length(clip.object()));
      if (available <= 0 || used <= 0) {
        continue;
      }
      double before = Math.max(0, start);
      double after = Math.max(0, available - start - used);
      if (Math.min(before, after) < SHORT_HANDLE_SECONDS) {
        String text = "%s in %s: %s s before, %s s after";
        places.add(
            new Place(
                clip.object(),
                text.formatted(
                    MobInfo.name(source),
                    FileRules.owner(clip.object()),
                    seconds(before),
                    seconds(after))));
      }
    }
    return places;
  }

  private static List<Place> effects(Project project) {
    Map<String, List<AafObject>> byName = new LinkedHashMap<>();
    for (AafObject sequence : project.sequences()) {
      Project.walk(
          sequence,
          o -> {
            if (o.isA("OperationGroup")) {
              byName.computeIfAbsent(Values.effectName(o), k -> new ArrayList<>()).add(o);
            }
          });
    }
    return repeated(byName);
  }

  private static List<Place> unnamed(Project project) {
    return project.mobs().mobs().stream()
        .filter(m -> m.isA("CompositionMob") || m.isA("MasterMob"))
        .filter(m -> m.text("Name").filter(n -> !n.isBlank()).isEmpty())
        .map(m -> new Place(m, MobInfo.role(m) + " " + FileRules.identifier(m)))
        .toList();
  }

  private static List<Place> noTimecode(Project project) {
    return project.mobs().main().stream()
        .filter(m -> m.isA("CompositionMob"))
        .filter(m -> m.children("Slots").stream().noneMatch(HandoverRules::holdsTimecode))
        .map(m -> new Place(m, MobInfo.name(m)))
        .toList();
  }

  private static boolean holdsTimecode(AafObject slot) {
    List<AafObject> found = new ArrayList<>();
    Project.walk(
        slot,
        o -> {
          if (o.isA("Timecode") || o.isA("TimecodeStream")) {
            found.add(o);
          }
        });
    return !found.isEmpty();
  }

  private static List<Place> noSourceTimecode(Project project) {
    List<Place> places = new ArrayList<>();
    Set<AafObject> seen = new HashSet<>();
    for (Clip clip : project.clips()) {
      AafObject source = project.mobs().sourceOf(clip.object()).orElse(null);
      if (source != null
          && !source.isA("CompositionMob")
          && seen.add(source)
          && SourceChain.of(clip.object(), clip.rate(), project.mobs()).stream()
              .allMatch(s -> s.timecode() == null)) {
        places.add(new Place(source, MobInfo.name(source)));
      }
    }
    return places;
  }
}
