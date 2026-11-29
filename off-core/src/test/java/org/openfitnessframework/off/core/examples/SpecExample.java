package org.openfitnessframework.off.core.examples;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.canon.Digests;
import org.openfitnessframework.off.core.json.JsonArray;
import org.openfitnessframework.off.core.json.JsonBoolean;
import org.openfitnessframework.off.core.json.JsonObject;
import org.openfitnessframework.off.core.json.JsonString;
import org.openfitnessframework.off.core.json.JsonValue;
import org.openfitnessframework.off.core.json.OffJson;
import org.openfitnessframework.off.core.model.ArtifactRef;
import org.openfitnessframework.off.core.model.Digest;
import org.openfitnessframework.off.core.resolve.ArtifactResolver;
import org.openfitnessframework.off.core.resolve.InMemoryResolver;
import org.openfitnessframework.off.core.resolve.LocalDirectoryResolver;

/**
 * One vendored example folder: its manifest, artifact index, OFF objects, generated report JWS and
 * expected decisions (PROJ-12). Driven by {@code src/manifest.json} and {@code artifacts.json}
 * only, so a new report or guide needs no code change (EC-2, EC-4).
 */
final class SpecExample {

  /** An entry of {@code artifacts.json}. */
  record IndexEntry(String id, String digest, String path) {

    ArtifactRef ref() {
      return new ArtifactRef(id, new Digest(Digest.SHA_256, digest));
    }
  }

  /** A manifest entry with {@code sign}: a report to be signed. */
  record Report(String id, String output, String credentialOutput, String key, String kid) {}

  /** A manifest entry with {@code index: false}: an expected decision. */
  record ExpectedDecision(String id, String output) {}

  private final String name;
  private final Path dir;
  private final Map<String, String> keys;
  private final List<IndexEntry> index;
  private final List<Report> reports;
  private final List<ExpectedDecision> decisions;
  private @Nullable Map<String, byte[]> jws;

  private SpecExample(
      String name,
      Path dir,
      Map<String, String> keys,
      List<IndexEntry> index,
      List<Report> reports,
      List<ExpectedDecision> decisions) {
    this.name = name;
    this.dir = dir;
    this.keys = keys;
    this.index = index;
    this.reports = reports;
    this.decisions = decisions;
  }

  static SpecExample load(String name, Path dir) {
    JsonObject manifest = object(json(dir.resolve("src/manifest.json")));
    Map<String, String> keys = new LinkedHashMap<>();
    manifest
        .get("keys")
        .ifPresent(k -> object(k).members().forEach((n, v) -> keys.put(n, string(v))));
    List<Report> reports = new ArrayList<>();
    List<ExpectedDecision> decisions = new ArrayList<>();
    for (JsonValue element : array(member(manifest, "artifacts"))) {
      JsonObject entry = object(element);
      String id = string(member(entry, "id"));
      String output = string(member(entry, "output"));
      Optional<JsonValue> sign = entry.get("sign");
      if (sign.isPresent()) {
        JsonObject s = object(sign.get());
        reports.add(
            new Report(
                id,
                output,
                string(member(entry, "credentialOutput")),
                string(member(s, "key")),
                string(member(s, "kid"))));
      } else if (entry.get("index").filter(v -> v.equals(JsonBoolean.FALSE)).isPresent()) {
        decisions.add(new ExpectedDecision(id, output));
      }
    }
    List<IndexEntry> index = new ArrayList<>();
    for (JsonValue element :
        array(member(object(json(dir.resolve("artifacts.json"))), "artifacts"))) {
      JsonObject entry = object(element);
      index.add(
          new IndexEntry(
              string(member(entry, "id")),
              string(member(object(member(entry, "digest")), "value")),
              string(member(entry, "path"))));
    }
    return new SpecExample(
        name, dir, Map.copyOf(keys), List.copyOf(index), List.copyOf(reports), decisions);
  }

  String name() {
    return name;
  }

  Path dir() {
    return dir;
  }

  List<IndexEntry> index() {
    return index;
  }

  List<Report> reports() {
    return reports;
  }

  List<ExpectedDecision> decisions() {
    return decisions;
  }

  Map<String, String> keys() {
    return keys;
  }

  IndexEntry indexEntry(String path) {
    return index.stream()
        .filter(e -> e.path().equals(path))
        .findFirst()
        .orElseThrow(() -> new AssertionError(name + ": " + path + " is not in artifacts.json"));
  }

  byte[] bytes(String path) {
    try {
      return Files.readAllBytes(dir.resolve(path));
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  JsonValue tree(String path) {
    return json(dir.resolve(path));
  }

  /** The committed OFF objects: every {@code *.json} outside {@code src/}, except the index. */
  List<String> objectPaths() {
    try (Stream<Path> files = Files.walk(dir)) {
      return files
          .filter(Files::isRegularFile)
          .map(p -> dir.relativize(p).toString().replace('\\', '/'))
          .filter(p -> p.endsWith(".json"))
          .filter(p -> !p.startsWith("src/") && !p.equals(LocalDirectoryResolver.INDEX_FILE))
          .sorted()
          .toList();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  /** The index entries of evaluation requests. */
  List<IndexEntry> requests() {
    return index.stream()
        .filter(e -> e.path().endsWith(".json"))
        .filter(e -> "EvaluationRequest".equals(type(tree(e.path()))))
        .toList();
  }

  /** The index entries of assertion definitions. */
  List<IndexEntry> definitions() {
    return index.stream()
        .filter(e -> e.path().endsWith(".json"))
        .filter(e -> "AssertionDefinition".equals(type(tree(e.path()))))
        .toList();
  }

  /** The index entry of the trust policy (exactly one). */
  IndexEntry trustPolicy() {
    List<IndexEntry> policies =
        index.stream()
            .filter(e -> e.path().endsWith(".json"))
            .filter(e -> "TrustPolicy".equals(type(tree(e.path()))))
            .toList();
    if (policies.size() != 1) {
      throw new AssertionError(name + ": expected one trust policy, found " + policies.size());
    }
    return policies.getFirst();
  }

  /** Whether a request of this example declares an extension (clinical trial; AC-12, EC-4). */
  boolean usesExtensions() {
    return requests().stream().anyMatch(r -> !requiredExtensions(tree(r.path())).isEmpty());
  }

  /** The {@code requiredExtensions} of an object, empty if absent. */
  static List<JsonValue> requiredExtensions(JsonValue object) {
    return object instanceof JsonObject o && o.get("requiredExtensions").isPresent()
        ? array(o.get("requiredExtensions").get())
        : List.of();
  }

  /**
   * The generated JWS by output path. On first use every report is signed (RFC 6979) and its
   * SHA-256 compared with {@code artifacts.json}; a mismatch fails with "example &lt;name&gt; out
   * of sync: &lt;report&gt;" before anything else of the example is verified or evaluated (AC-5,
   * AC-6).
   */
  synchronized Map<String, byte[]> jws() {
    Map<String, byte[]> generated = jws;
    if (generated == null) {
      generated = new LinkedHashMap<>();
      for (Report report : reports) {
        byte[] bytes = generate(report);
        IndexEntry pinned = indexEntry(report.output());
        if (!Digests.sha256(bytes).value().equals(pinned.digest())) {
          throw new AssertionError("example " + name + " out of sync: " + report.output());
        }
        generated.put(report.output(), bytes);
      }
      jws = Map.copyOf(generated);
      generated = jws;
    }
    return generated;
  }

  /** The generated JWS of one report (see {@link #jws()}). */
  byte[] jws(Report report) {
    return Objects.requireNonNull(jws().get(report.output()), report.output());
  }

  /** Signs one report from its committed credential with its TEST ONLY key. */
  byte[] generate(Report report) {
    String keyPath = "src/" + Objects.requireNonNull(keys.get(report.key()), "key " + report.key());
    Rfc6979.PrivateKey key = Rfc6979.PrivateKey.ofJwk(object(tree(keyPath)));
    return Rfc6979.signCredential(key, report.kid(), tree(report.credentialOutput()));
  }

  /**
   * The resolver of AC-10: the example's {@code artifacts.json} over the folder first, then the
   * generated JWS and the extra artifacts in memory.
   */
  ArtifactResolver resolver(Map<String, byte[]> extra) {
    Validation<LocalDirectoryResolver> local = LocalDirectoryResolver.open(dir);
    if (!local.isValid()) {
      throw new AssertionError(name + ": artifacts.json: " + local.violations());
    }
    InMemoryResolver.Builder memory = InMemoryResolver.builder();
    for (Report report : reports) {
      memory.add(report.id(), jws(report));
    }
    extra.forEach(memory::add);
    return new FirstFound(List.of(local.value(), memory.build()));
  }

  /** Tries each resolver in order and returns the first artifact found. */
  private record FirstFound(List<ArtifactResolver> resolvers) implements ArtifactResolver {
    @Override
    public Lookup lookup(ArtifactRef ref) {
      List<String> reasons = new ArrayList<>();
      for (ArtifactResolver resolver : resolvers) {
        Lookup lookup = resolver.lookup(ref);
        if (lookup instanceof Found) {
          return lookup;
        }
        reasons.add(((Missing) lookup).reason());
      }
      return Lookup.missing(String.join("; ", reasons));
    }
  }

  // --- JSON helpers -------------------------------------------------------------------------

  static JsonValue json(Path path) {
    try {
      Validation<JsonValue> parsed = OffJson.parse(Files.readAllBytes(path));
      if (!parsed.isValid()) {
        throw new AssertionError(path + ": " + parsed.violations());
      }
      return parsed.value();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  /** The {@code type} member as string, "VerifiableCredential" for a credential, else null. */
  static @Nullable String type(JsonValue tree) {
    if (tree instanceof JsonObject o) {
      Optional<JsonValue> type = o.get("type");
      if (type.isPresent() && type.get() instanceof JsonString s) {
        return s.value();
      }
      if (type.isPresent()
          && type.get() instanceof JsonArray a
          && a.elements().contains(new JsonString("VerifiableCredential"))) {
        return "VerifiableCredential";
      }
    }
    return null;
  }

  static JsonValue member(JsonObject object, String name) {
    return object.get(name).orElseThrow(() -> new AssertionError("missing member " + name));
  }

  static JsonObject object(JsonValue value) {
    if (value instanceof JsonObject o) {
      return o;
    }
    throw new AssertionError("not an object: " + value);
  }

  static List<JsonValue> array(JsonValue value) {
    if (value instanceof JsonArray a) {
      return a.elements();
    }
    throw new AssertionError("not an array: " + value);
  }

  static String string(JsonValue value) {
    if (value instanceof JsonString s) {
      return s.value();
    }
    throw new AssertionError("not a string: " + value);
  }

  @Override
  public String toString() {
    return name;
  }
}
