package org.openfitnessframework.off.conformance;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.json.JsonArray;
import org.openfitnessframework.off.core.json.JsonLimits;
import org.openfitnessframework.off.core.json.JsonObject;
import org.openfitnessframework.off.core.json.JsonPointer;
import org.openfitnessframework.off.core.json.JsonString;
import org.openfitnessframework.off.core.json.JsonValue;
import org.openfitnessframework.off.core.json.OffJson;
import org.openfitnessframework.off.core.model.ArtifactRef;
import org.openfitnessframework.off.core.resolve.ArtifactResolver;
import org.openfitnessframework.off.core.resolve.LocalDirectoryResolver;
import org.openfitnessframework.off.core.resolve.Resolution;
import org.openfitnessframework.off.core.resolve.VerifiedResolution;

/**
 * A case directory (AC-7, AC-8): {@code case.json} with its {@code inputs}, and the artifact index
 * read by the PROJ-5 {@link LocalDirectoryResolver}. Every problem is a {@link CaseException}.
 *
 * <p>Reads only {@code case.json}, the index and the files the index lists.
 */
final class CaseDirectory {

  /** The case file in the case directory. */
  static final String CASE_FILE = "case.json";

  /** The reason for an artifact the index does not list (no local path, AC-10). */
  static final String NOT_IN_INDEX = "not in the case's artifact index";

  /** The reason for a listed artifact whose file cannot be read (no local path, AC-10). */
  static final String NOT_READABLE =
      "listed in the case's artifact index, but its file cannot be read from the case directory";

  private final JsonObject inputs;
  private final LocalDirectoryResolver resolver;
  private final VerifiedResolution resolution;

  private CaseDirectory(JsonObject inputs, LocalDirectoryResolver resolver) {
    this.inputs = inputs;
    this.resolver = resolver;
    this.resolution = VerifiedResolution.of(resolver);
  }

  /** Reads {@code case.json} and opens the index of an existing case directory. */
  static CaseDirectory open(Path dir) {
    Path file = dir.resolve(CASE_FILE);
    if (!Files.isRegularFile(file)) {
      throw new CaseException(CASE_FILE + " is missing in " + dir);
    }
    if (!confined(dir, file)) {
      throw new CaseException(CASE_FILE + " lies outside the case directory (symbolic link)");
    }
    Validation<JsonValue> json = OffJson.parse(read(file));
    if (!json.isValid()) {
      throw CaseException.of(CASE_FILE + " is not strict JSON", json.violations());
    }
    if (!(json.value() instanceof JsonObject object)) {
      throw new CaseException(CASE_FILE + " is not a JSON object");
    }
    if (!(object.members().get("inputs") instanceof JsonObject inputs)) {
      throw new CaseException(
          CASE_FILE
              + (object.members().containsKey("inputs")
                  ? ": inputs is not an object"
                  : ": the member inputs is missing"));
    }
    Path indexDir = indexDirectory(dir, inputs);
    if (!Files.isRegularFile(indexDir.resolve(LocalDirectoryResolver.INDEX_FILE))) {
      throw new CaseException("the artifact index is missing: " + indexPath(inputs));
    }
    Validation<LocalDirectoryResolver> resolver = LocalDirectoryResolver.open(indexDir);
    if (!resolver.isValid()) {
      throw CaseException.of(
          "the artifact index " + indexPath(inputs) + " is invalid", resolver.violations());
    }
    return new CaseDirectory(inputs, resolver.value());
  }

  /** AC-5: the real path of a file (after symbolic links) lies inside the directory. */
  private static boolean confined(Path dir, Path file) {
    try {
      return file.toRealPath().startsWith(dir.toRealPath());
    } catch (IOException e) {
      throw new CaseException(CASE_FILE + " cannot be read: " + e.getMessage());
    }
  }

  private static byte[] read(Path file) {
    // read one byte more than the strict reader accepts, so a huge file is RESOURCE_LIMIT
    try (InputStream in = Files.newInputStream(file)) {
      return in.readNBytes(JsonLimits.DEFAULTS.maxDocumentBytes() + 1);
    } catch (IOException e) {
      throw new CaseException(CASE_FILE + " cannot be read: " + e.getMessage());
    }
  }

  private static String indexPath(JsonObject inputs) {
    return inputs.members().get("artifacts") instanceof JsonString s
        ? s.value()
        : LocalDirectoryResolver.INDEX_FILE;
  }

  /**
   * The directory of the index: {@code inputs.artifacts} is a confined relative path whose last
   * segment is {@code artifacts.json}, the fixed name of the PROJ-5 index (see design.md).
   */
  private static Path indexDirectory(Path dir, JsonObject inputs) {
    JsonValue value = inputs.members().get("artifacts");
    if (value == null) {
      return dir;
    }
    if (!(value instanceof JsonString s)) {
      throw new CaseException("/inputs/artifacts is not a string");
    }
    String path = s.value();
    String[] segments = path.split("/", -1);
    boolean confined = !path.contains("\\") && !path.contains(":");
    for (String segment : segments) {
      confined &= !segment.isEmpty() && !segment.equals(".") && !segment.equals("..");
    }
    if (!confined || !segments[segments.length - 1].equals(LocalDirectoryResolver.INDEX_FILE)) {
      throw new CaseException(
          "/inputs/artifacts must be a relative path to a file named "
              + LocalDirectoryResolver.INDEX_FILE
              + ": "
              + path);
    }
    Path result = dir;
    for (int i = 0; i < segments.length - 1; i++) {
      result = result.resolve(segments[i]);
    }
    return result;
  }

  /**
   * The resolver over the case's index for the evaluator. A "missing" answer carries a reason
   * without a local path, so a decision does not depend on where the case lies (AC-10, AC-21).
   */
  ArtifactResolver resolver() {
    return ref ->
        switch (resolver.lookup(ref)) {
          case ArtifactResolver.Found found -> found;
          case ArtifactResolver.Missing missing ->
              ArtifactResolver.Lookup.missing(
                  missing.reason().startsWith(LocalDirectoryResolver.INDEX_FILE + " in ")
                      ? NOT_IN_INDEX
                      : NOT_READABLE);
        };
  }

  /** A required {@code ArtifactRef} member of {@code inputs}. */
  ArtifactRef ref(String name) {
    return ref(required(name), pointer(name));
  }

  /** An optional array of {@code ArtifactRef}s, or {@code null} if absent. */
  @Nullable List<ArtifactRef> refs(String name) {
    JsonValue value = inputs.members().get(name);
    if (value == null) {
      return null;
    }
    if (!(value instanceof JsonArray array)) {
      throw new CaseException(pointer(name) + " is not an array");
    }
    List<ArtifactRef> refs = new ArrayList<>();
    for (int i = 0; i < array.elements().size(); i++) {
      refs.add(ref(array.elements().get(i), JsonPointer.append(pointer(name), i)));
    }
    return refs;
  }

  /** A required string member of {@code inputs}. */
  String string(String name) {
    String value = optionalString(name);
    if (value == null) {
      throw new CaseException("the member " + pointer(name) + " is missing");
    }
    return value;
  }

  /** An optional string member of {@code inputs}, or {@code null} if absent. */
  @Nullable String optionalString(String name) {
    JsonValue value = inputs.members().get(name);
    if (value == null) {
      return null;
    }
    if (!(value instanceof JsonString s)) {
      throw new CaseException(pointer(name) + " is not a string");
    }
    return s.value();
  }

  /**
   * The verified bytes of an input artifact: it must be in the index and match its digest (AC-3).
   */
  byte[] bytes(ArtifactRef ref, String pointer) {
    return switch (resolution.resolve(ref)) {
      case Resolution.Verified verified -> verified.bytes();
      case Resolution.NotFound notFound ->
          throw new CaseException(pointer + " " + ref.id() + ": " + notFound.message());
      case Resolution.DigestMismatch mismatch ->
          throw new CaseException(pointer + " " + ref.id() + ": " + mismatch.message());
      case Resolution.ResourceLimit limit ->
          throw new CaseException(pointer + " " + ref.id() + ": " + limit.message());
    };
  }

  static String pointer(String name) {
    return JsonPointer.append("/inputs", name);
  }

  private JsonValue required(String name) {
    JsonValue value = inputs.members().get(name);
    if (value == null) {
      throw new CaseException("the member " + pointer(name) + " is missing");
    }
    return value;
  }

  private static ArtifactRef ref(JsonValue value, String pointer) {
    Validation<ArtifactRef> ref = ArtifactRef.read(value);
    if (!ref.isValid()) {
      throw CaseException.of(pointer + " is not an ArtifactRef", ref.violations());
    }
    return ref.value();
  }
}
