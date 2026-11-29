package org.openfitnessframework.off.core.examples;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.DynamicTest.dynamicTest;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Properties;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.DynamicContainer;
import org.junit.jupiter.api.DynamicNode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;
import org.openfitnessframework.off.core.canon.Digests;

/** The vendored copy of the specification examples (PROJ-12 AC-1, AC-2, AC-4, AC-16). */
class VendoredCopyTest {

  @Test
  @DisplayName("AC-1: the copy has the four examples with src/manifest.json and TEST ONLY keys")
  void fourExamples() {
    assertThat(SpecExamples.all()).extracting(SpecExample::name).containsAll(SpecExamples.REQUIRED);
    for (SpecExample example : SpecExamples.all()) {
      assertThat(example.reports()).as(example.name()).isNotEmpty();
      assertThat(example.keys()).as(example.name()).isNotEmpty();
      example
          .keys()
          .values()
          .forEach(key -> {
            assertThat(key).as(example.name()).matches("keys/TEST-ONLY-.+\\.private\\.jwk\\.json");
            assertThat(example.dir().resolve("src").resolve(key)).isRegularFile();
          });
    }
  }

  @Test
  @DisplayName("AC-1: the copy contains no *.jwt file")
  void noJws() throws IOException {
    try (Stream<Path> files = Files.walk(SpecExamples.root())) {
      assertThat(files.filter(p -> p.getFileName().toString().endsWith(".jwt"))).isEmpty();
    }
  }

  @Test
  @DisplayName("AC-2 / AC-16: SOURCE.properties records repository, pinned commit and date")
  void source() {
    Properties source = SpecExamples.source();
    assertThat(source.getProperty("repository"))
        .isEqualTo("https://github.com/open-fitness-framework/off-specification");
    assertThat(source.getProperty("commit"))
        .matches("[0-9a-f]{40}")
        .isEqualTo(SpecExamples.PINNED_COMMIT);
    assertThat(source.getProperty("path")).isEqualTo("spec/0.3/examples");
    assertThat(LocalDate.parse(source.getProperty("copied"))).isNotNull();
  }

  @TestFactory
  @DisplayName("AC-4: every committed artifact of artifacts.json exists with its digest")
  Stream<DynamicNode> digests() {
    return SpecExamples.all().stream()
        .map(example ->
            DynamicContainer.dynamicContainer(
                SpecExamples.label(example.name()),
                example.index().stream()
                    .map(entry ->
                        dynamicTest(
                            entry.path(),
                            () -> {
                              Path file = example.dir().resolve(entry.path());
                              if (entry.path().endsWith(".jwt")) {
                                assertThat(file).doesNotExist();
                                assertThat(example.reports())
                                    .extracting(SpecExample.Report::output)
                                    .contains(entry.path());
                              } else {
                                assertThat(file).isRegularFile();
                                assertThat(Digests.sha256(example.bytes(entry.path())).value())
                                    .as("example %s: %s", example.name(), entry.path())
                                    .isEqualTo(entry.digest());
                              }
                            }))));
  }

  @Test
  @DisplayName("AC-4: every example has an index with at least one request and definition")
  void indexContent() {
    for (SpecExample example : SpecExamples.all()) {
      assertThat(example.index()).as(example.name()).isNotEmpty();
      assertThat(example.requests()).as(example.name()).isNotEmpty();
      assertThat(example.definitions()).as(example.name()).isNotEmpty();
      assertThat(List.of(example.trustPolicy())).hasSize(1);
    }
  }
}
