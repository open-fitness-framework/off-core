package org.openfitnessframework.off.core.resolve;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Source checks for the packages of PROJ-5 (canon, resolve). */
class QualityTest {

  static final Path MAIN = Path.of("src/main/java/org/openfitnessframework/off/core");
  static final Set<String> FILE_ACCESS =
      Set.of("LocalDirectoryResolver.java", "ContentAddressedResolver.java", "ConfinedFiles.java");

  static List<Path> sources() throws IOException {
    try (Stream<Path> canon = Files.list(MAIN.resolve("canon"));
        Stream<Path> resolve = Files.list(MAIN.resolve("resolve"))) {
      return Stream.concat(canon, resolve).filter(p -> p.toString().endsWith(".java")).toList();
    }
  }

  @Test
  @DisplayName("AC-29: no network, no clock and no global mutable state in canon and resolve")
  void noNetworkClockOrGlobalState() throws IOException {
    List<Path> sources = sources();
    assertThat(sources).hasSizeGreaterThan(8);
    for (Path p : sources) {
      String s = Files.readString(p, StandardCharsets.UTF_8);
      assertThat(s)
          .as(p.toString())
          .doesNotContain("java.net.")
          .doesNotContain("java.time.")
          .doesNotContain("currentTimeMillis")
          .doesNotContain("nanoTime")
          .doesNotContain("HttpClient")
          .doesNotContainPattern("static (?!final)[A-Za-z<>\\[\\], ]+ [a-zA-Z_]+ *(=|;)");
    }
  }

  @Test
  @DisplayName("AC-29: file access only in the two directory resolvers")
  void fileAccessOnlyInDirectoryResolvers() throws IOException {
    for (Path p : sources()) {
      String s = Files.readString(p, StandardCharsets.UTF_8);
      if (!FILE_ACCESS.contains(p.getFileName().toString())) {
        assertThat(s)
            .as(p.toString())
            .doesNotContain("java.nio.file")
            .doesNotContain("java.io.File");
      }
    }
  }
}
