package org.openfitnessframework.off.core.produce;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Source and class checks of the produce package (AC-18). */
class ProduceQualityTest {

  static final Path MAIN = Path.of("src/main/java/org/openfitnessframework/off/core/produce");

  static List<Path> sources() throws IOException {
    try (Stream<Path> files = Files.list(MAIN)) {
      return files.filter(p -> p.toString().endsWith(".java")).toList();
    }
  }

  @Test
  @DisplayName("AC-18: no network, file system, clock or global mutable state in produce")
  void noNetworkFilesClockOrGlobalState() throws IOException {
    List<Path> sources = sources();
    assertThat(sources).hasSizeGreaterThan(8);
    for (Path p : sources) {
      String s = Files.readString(p, StandardCharsets.UTF_8);
      assertThat(s)
          .as(p.toString())
          .doesNotContain("java.net.")
          .doesNotContain("java.nio.file")
          .doesNotContain("java.io.File")
          .doesNotContain("Instant.now")
          .doesNotContain("Clock")
          .doesNotContain("currentTimeMillis")
          .doesNotContain("nanoTime")
          .doesNotContain("Random")
          .doesNotContainPattern("static (?!final)[A-Za-z<>\\[\\], ]+ [a-zA-Z_]+ *(=|;)");
    }
  }

  @Test
  @DisplayName("AC-18: every field of the helpers is final; façades have no instance state")
  void stateless() {
    for (Class<?> type :
        List.of(
            Records.class,
            RecordDraft.class,
            EvidenceItems.class,
            ReportIssuer.class,
            IssuedReport.class,
            ArtifactBytes.class,
            RequestAssembler.class,
            AssembledRequest.class,
            Preflight.class)) {
      for (Field f : type.getDeclaredFields()) {
        assertThat(Modifier.isFinal(f.getModifiers())).as(type + "." + f.getName()).isTrue();
      }
    }
    for (Class<?> facade :
        List.of(
            Records.class,
            EvidenceItems.class,
            ReportIssuer.class,
            RequestAssembler.class,
            Preflight.class)) {
      assertThat(facade.getDeclaredFields())
          .as(facade.getName())
          .allMatch(f -> Modifier.isStatic(f.getModifiers()));
    }
  }
}
