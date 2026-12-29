package com.bbrownsound.aafviewer.core;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;
import org.apache.poi.poifs.filesystem.POIFSFileSystem;

/**
 * An open AAF file. The object tree is read when the file is opened; embedded media is read only on
 * request, which is why the file stays open until {@link #close}.
 */
public final class AafFile implements AutoCloseable {

  private final Path path;
  private final POIFSFileSystem container;
  private final AafObject root;
  private final MetaDictionary dictionary;
  private final List<List<Integer>> referencePaths;
  private final List<String> problems;
  private final Map<Integer, Map<String, AafObject>> referenceTargets = new HashMap<>();
  private Map<String, String> definitionNames;

  private AafFile(Path path, POIFSFileSystem container) throws AafFormatException {
    this.path = path;
    this.container = container;
    TreeReader reader = new TreeReader(this);
    root = reader.readTree(container.getRoot());
    referencePaths = reader.readReferencePaths(container.getRoot());
    problems = List.copyOf(reader.problems());
    AafObject definitions = child(root, BuiltIns.META_DICTIONARY);
    if (definitions == null || child(root, BuiltIns.HEADER) == null) {
      throw new AafFormatException(
          path.getFileName() + " has no AAF header. It may be another format, or incomplete.");
    }
    dictionary = MetaDictionary.read(definitions);
  }

  /**
   * Opens a file for reading.
   *
   * @throws AafFormatException if it is not an AAF file, or is too damaged to open
   * @throws IOException if the file cannot be read
   */
  public static AafFile open(Path path) throws IOException {
    if (!Files.isRegularFile(path)) {
      throw new AafFormatException(path + " does not exist or is not a file.");
    }
    if (!Files.isReadable(path)) {
      throw new AafFormatException("You do not have permission to read " + path + ".");
    }
    POIFSFileSystem container = null;
    try {
      container = new POIFSFileSystem(path.toFile(), true);
      AafFile file = new AafFile(path, container);
      container = null;
      return file;
    } catch (AafFormatException e) {
      throw e;
    } catch (IOException | RuntimeException | StackOverflowError e) {
      // POI reports some kinds of damage with unchecked exceptions, and follows folders inside
      // folders
      // to any depth.
      throw new AafFormatException(
          path.getFileName() + " is not an AAF file, or it is damaged or incomplete.", e);
    } finally {
      if (container != null) {
        container.close();
      }
    }
  }

  public Path path() {
    return path;
  }

  /** The top of the tree. It owns the header and the dictionary of classes and types. */
  public AafObject root() {
    return root;
  }

  /** The header, which leads to everything that is not a class or type definition. */
  public AafObject header() {
    return child(root, BuiltIns.HEADER);
  }

  public MetaDictionary dictionary() {
    return dictionary;
  }

  /** The object that describes a class, or empty for a class this file does not describe. */
  public Optional<AafObject> definitionOf(ClassDef type) {
    return classDefinitions().filter(d -> type.id().toString().equals(d.key())).findFirst();
  }

  /** The class that an object describes, or empty when the object is not the definition of one. */
  public Optional<ClassDef> classDescribedBy(AafObject object) {
    return classDefinitions()
        .filter(d -> d == object)
        .findFirst()
        .map(d -> dictionary.classDef(Auid.parse(d.key())));
  }

  private Stream<AafObject> classDefinitions() {
    AafProperty definitions =
        child(root, BuiltIns.META_DICTIONARY).property(BuiltIns.CLASS_DEFINITIONS);
    return definitions == null ? Stream.empty() : definitions.children().stream();
  }

  /** Every mob: compositions, master mobs and sources. */
  public List<AafObject> mobs() {
    return header().children("Content").stream()
        .flatMap(content -> content.children("Mobs").stream())
        .toList();
  }

  /** What was skipped because it was damaged or missing. Empty for a healthy file. */
  public List<String> problems() {
    return problems;
  }

  /** Finds the object a weak reference points at, or null when the file does not contain it. */
  AafObject resolve(int tag, String key) {
    return referenceTargets.computeIfAbsent(tag, this::indexTargets).get(key);
  }

  /** The name of a definition, such as an effect or codec, or null when it is not in the file. */
  String definitionName(String key) {
    if (definitionNames == null) {
      Map<String, String> names = new HashMap<>();
      // Set before it is filled, because decoding a damaged name can lead back here.
      definitionNames = names;
      for (AafObject dict : header().children("Dictionary")) {
        for (AafProperty set : dict.properties()) {
          for (AafObject definition : set.children()) {
            definition.text("Name").ifPresent(name -> names.put(definition.key(), name));
          }
        }
      }
    }
    return definitionNames.get(key);
  }

  private Map<String, AafObject> indexTargets(int tag) {
    Map<String, AafObject> targets = new HashMap<>();
    if (tag < referencePaths.size()) {
      List<AafObject> level = List.of(root);
      for (int pid : referencePaths.get(tag)) {
        level =
            level.stream()
                .map(o -> o.property(pid))
                .filter(p -> p != null)
                .flatMap(p -> p.children().stream())
                .toList();
      }
      for (AafObject object : level) {
        targets.put(object.key(), object);
      }
    }
    return targets;
  }

  private static AafObject child(AafObject parent, int pid) {
    AafProperty property = parent.property(pid);
    return property == null || property.children().isEmpty()
        ? null
        : property.children().getFirst();
  }

  @Override
  public void close() throws IOException {
    container.close();
  }
}
