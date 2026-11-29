package org.openfitnessframework.off.core.examples;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Properties;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;

/**
 * The vendored worked examples of the specification (PROJ-12): discovery, the source record and the
 * display labels of examples and guide sections.
 */
final class SpecExamples {

  /** The commit the copy must come from (AC-16, off-specification#24 merged). */
  static final String PINNED_COMMIT = "6caf96d88144d33ad4200ed0685f06462a8c3778";

  /** The four examples the copy must contain (AC-1). */
  static final List<String> REQUIRED =
      List.of(
          "appendix-a",
          "inspire-road-network",
          "tree-vitality-orthoimagery",
          "clinical-trial-submission");

  private static final Map<String, String> EXAMPLE_LABELS =
      Map.of(
          "appendix-a", "Appendix A",
          "inspire-road-network", "INSPIRE guide",
          "tree-vitality-orthoimagery", "Tree-vitality guide",
          "clinical-trial-submission", "Clinical trial guide");

  /** Guide section and decision, by example folder and request path. */
  private static final Map<String, String> DECISION_LABELS =
      Map.of(
          "appendix-a/request.json", "§A.5: decision for the A.4 request",
          "inspire-road-network/requests/2026-03-23-geobasis-tn-ro.json",
              "§7: decision for snapshot 1",
          "inspire-road-network/requests/2026-05-15-geobasis-tn-ro.json",
              "§9: decision for snapshot 2",
          "tree-vitality-orthoimagery/requests/2026-11-16-a.json", "§7: decision for asset A",
          "tree-vitality-orthoimagery/requests/2026-11-16-b.json", "§7: decision for asset B",
          "tree-vitality-orthoimagery/requests/2026-11-27-a.json", "§9: re-evaluation of asset A",
          "clinical-trial-submission/requests/aur-301-2026-11-13.json", "§7: decision 1",
          "clinical-trial-submission/requests/aur-301-2026-11-20.json", "§9: decision 2");

  private static final Map<String, SpecExample> CACHE = new ConcurrentHashMap<>();

  private SpecExamples() {}

  /** The folder of the vendored copy on the test class path. */
  static Path root() {
    URL url = Objects.requireNonNull(SpecExamples.class.getResource("/spec-examples"), "copy");
    try {
      return Path.of(url.toURI());
    } catch (URISyntaxException e) {
      throw new IllegalStateException(e);
    }
  }

  /** The source record next to the copy (AC-2). */
  static Properties source() {
    Properties properties = new Properties();
    try (InputStream in = Files.newInputStream(root().resolve("SOURCE.properties"))) {
      properties.load(in);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
    return properties;
  }

  /** Every example folder with {@code src/manifest.json}, sorted by name (EC-2, EC-4). */
  static List<SpecExample> all() {
    try (Stream<Path> folders = Files.list(root())) {
      return folders
          .filter(p -> Files.isRegularFile(p.resolve("src/manifest.json")))
          .map(p -> p.getFileName().toString())
          .sorted()
          .map(SpecExamples::get)
          .toList();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  /** One example, loaded once per test run (the generated JWS are cached with it). */
  static SpecExample get(String name) {
    return CACHE.computeIfAbsent(name, n -> SpecExample.load(n, root().resolve(n)));
  }

  /** The display label of an example ("INSPIRE guide"); the folder name for unknown examples. */
  static String label(String example) {
    return EXAMPLE_LABELS.getOrDefault(example, example);
  }

  /**
   * The display label of a decision ("INSPIRE guide §7: decision for snapshot 1"); for an unknown
   * request "&lt;example&gt;: decision for &lt;request path&gt;".
   */
  static String decisionLabel(String example, String requestPath) {
    String section = DECISION_LABELS.get(example + "/" + requestPath);
    return section == null
        ? label(example) + ": decision for " + requestPath
        : label(example) + " " + section;
  }
}
