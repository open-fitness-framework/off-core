package org.openfitnessframework.off.conformance;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;
import org.openfitnessframework.off.core.canon.Digests;

/** Test helpers: the sample cases, temporary cases and in-process runs of the adapter. */
final class Cases {

  /** Appendix A artifact identifiers. */
  static final String REQUEST_ID = "https://city.example/evaluations/2026-11-28-1.json";

  static final String POLICY_ID = "https://city.example/policies/off/3.json";
  static final String PROFILE_ID = "https://profiles.example.org/building-heights/1.0.0.json";
  static final String COMPLETENESS_ID = "https://defs.example.org/off/attribute-completeness/1.0";
  static final String SCHEMA_ID = "https://defs.example.org/off/schema-conformity/1.0";
  static final String REPORT_ID = "https://validator.example/reports/2026-0042.jwt";

  private Cases() {}

  /** The folder of the sample cases on the test class path. */
  static Path samples() {
    return resource("/cases");
  }

  /** A sample case directory. */
  static Path sample(String name) {
    return samples().resolve(name);
  }

  /** Placeholder for the adapter version in expected results, so they hold for every release. */
  static final String VERSION_PLACEHOLDER = "@project.version@";

  /** The expected result of a sample case, with the adapter version of this build filled in. */
  static byte[] expected(String name) {
    String text =
        new String(bytes(resource("/expected").resolve(name + ".json")), StandardCharsets.UTF_8);
    return text.replace(VERSION_PLACEHOLDER, AdapterVersion.VERSION)
        .getBytes(StandardCharsets.UTF_8);
  }

  /** The bytes of a file of a sample case. */
  static byte[] sampleFile(String sample, String path) {
    return bytes(sample(sample).resolve(path));
  }

  static Path resource(String name) {
    URL url = Objects.requireNonNull(Cases.class.getResource(name), name);
    try {
      return Path.of(url.toURI());
    } catch (URISyntaxException e) {
      throw new IllegalStateException(e);
    }
  }

  static byte[] bytes(Path path) {
    try {
      return Files.readAllBytes(path);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  static void write(Path path, byte[] bytes) {
    try {
      Files.createDirectories(path.toAbsolutePath().getParent());
      Files.write(path, bytes);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  static void write(Path path, String text) {
    write(path, text.getBytes(StandardCharsets.UTF_8));
  }

  /** The JSON text of an {@code ArtifactRef}. */
  static String ref(String id, byte[] bytes) {
    return ref(id, Digests.sha256(bytes).value());
  }

  static String ref(String id, String digest) {
    return "{\"id\":\""
        + id
        + "\",\"digest\":{\"algorithm\":\"sha-256\",\"value\":\""
        + digest
        + "\"}}";
  }

  /** The result of one in-process run. */
  record Run(int exit, String stdout, String stderr, Path out) {

    byte[] result() {
      return bytes(out);
    }

    String text() {
      return new String(result(), StandardCharsets.UTF_8);
    }

    boolean written() {
      return Files.exists(out);
    }
  }

  /** Runs the adapter in-process, capturing stdout (must stay empty) and stderr. */
  static Run run(Path out, String... args) {
    ByteArrayOutputStream stdout = new ByteArrayOutputStream();
    ByteArrayOutputStream stderr = new ByteArrayOutputStream();
    PrintStream original = System.out;
    int exit;
    try (PrintStream capture = new PrintStream(stdout, true, StandardCharsets.UTF_8);
        PrintStream err = new PrintStream(stderr, true, StandardCharsets.UTF_8)) {
      System.setOut(capture);
      exit = Main.run(args, err);
    } finally {
      System.setOut(original);
    }
    return new Run(
        exit,
        stdout.toString(StandardCharsets.UTF_8),
        stderr.toString(StandardCharsets.UTF_8),
        out);
  }

  /** Runs a command on a case directory, writing to {@code out}. */
  static Run command(String command, Path caseDir, Path out, String... extra) {
    List<String> args = new ArrayList<>(List.of(command, "--case", caseDir.toString()));
    args.addAll(List.of("--out", out.toString()));
    args.addAll(List.of(extra));
    return run(out, args.toArray(String[]::new));
  }

  /** Copies a sample case into a fresh directory. */
  static Path copy(String sample, Path target) {
    Path source = sample(sample);
    try (Stream<Path> files = Files.walk(source)) {
      for (Path file : files.toList()) {
        Path to = target.resolve(source.relativize(file).toString());
        if (Files.isDirectory(file)) {
          Files.createDirectories(to);
        } else {
          Files.copy(file, to);
        }
      }
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
    return target;
  }

  /** Builds a case directory: artifacts with their index entries, then {@code case.json}. */
  static final class Builder {

    private final Path dir;
    private final List<String> entries = new ArrayList<>();
    private final Map<String, String> inputs = new LinkedHashMap<>();

    Builder(Path dir) {
      this.dir = dir;
    }

    /** Adds an artifact file and its index entry; returns the JSON text of its ArtifactRef. */
    String add(String id, String path, byte[] bytes) {
      write(dir.resolve(path), bytes);
      entries.add(
          "{\"id\":\""
              + id
              + "\",\"digest\":{\"algorithm\":\"sha-256\",\"value\":\""
              + Digests.sha256(bytes).value()
              + "\"},\"path\":\""
              + path
              + "\"}");
      return ref(id, bytes);
    }

    /** Adds a file of a sample case as an artifact. */
    String addSample(String sample, String id, String path) {
      return add(id, path, sampleFile(sample, path));
    }

    /** Sets an input member to raw JSON text. */
    Builder input(String name, String json) {
      inputs.put(name, json);
      return this;
    }

    /** Sets an input member to a JSON string. */
    Builder string(String name, String value) {
      return input(name, "\"" + value + "\"");
    }

    Path build() {
      write(dir.resolve("artifacts.json"), "{\"artifacts\":[" + String.join(",", entries) + "]}");
      List<String> members = new ArrayList<>();
      inputs.forEach((name, json) -> members.add("\"" + name + "\":" + json));
      write(dir.resolve("case.json"), "{\"inputs\":{" + String.join(",", members) + "}}");
      return dir;
    }
  }
}
