package org.openfitnessframework.off.core.examples;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** BouncyCastle stays in test scope; the example tests use no clock or network (AC-7, AC-15). */
class TestScopeTest {

  private static final String BOUNCY_CASTLE = "org" + ".bouncycastle";

  private static final Pattern DEPENDENCY =
      Pattern.compile("<dependency>(.*?)</dependency>", Pattern.DOTALL);

  /** The off-core module folder (Surefire's working directory). */
  private static Path module() {
    Path dir = Path.of("").toAbsolutePath();
    assertThat(dir.resolve("src/main/java")).isDirectory();
    return dir;
  }

  @Test
  @DisplayName("AC-7: bcprov is a test-scope dependency of off-core")
  void testScope() throws IOException {
    String pom = Files.readString(module().resolve("pom.xml"), StandardCharsets.UTF_8);
    Matcher dependency = DEPENDENCY.matcher(pom);
    int found = 0;
    while (dependency.find()) {
      String block = dependency.group(1);
      if (block.contains("<groupId>" + BOUNCY_CASTLE + "</groupId>")) {
        assertThat(block).contains("<scope>test</scope>");
        found++;
      }
    }
    assertThat(found).isEqualTo(1);
  }

  @Test
  @DisplayName("AC-7: neither off-core's main code nor the adapter depends on BouncyCastle")
  void mainCodeFree() throws IOException {
    Path module = module();
    Path adapter = module.resolveSibling("off-conformance-adapter");
    assertThat(mentioning(module.resolve("src/main"), BOUNCY_CASTLE)).isEmpty();
    assertThat(mentioning(adapter.resolve("src"), BOUNCY_CASTLE)).isEmpty();
    assertThat(Files.readString(adapter.resolve("pom.xml"), StandardCharsets.UTF_8))
        .doesNotContain(BOUNCY_CASTLE);
  }

  @Test
  @DisplayName("AC-15: the example tests use no clock and no network")
  void noClockNoNetwork() throws IOException {
    Path tests = module().resolve("src/test/java/org/openfitnessframework/off/core/examples");
    List<String> forbidden =
        List.of(
            "Instant" + ".now",
            "Clock" + ".system",
            "System" + ".currentTimeMillis",
            "LocalDate" + ".now",
            "java.net" + ".http",
            "java.net" + ".Socket",
            "java.net" + ".URLConnection",
            "open" + "Connection");
    for (String token : forbidden) {
      assertThat(mentioning(tests, token)).as(token).isEmpty();
    }
  }

  private static List<Path> mentioning(Path dir, String token) throws IOException {
    try (Stream<Path> files = Files.walk(dir)) {
      return files
          .filter(Files::isRegularFile)
          .filter(f -> {
            try {
              return Files.readString(f, StandardCharsets.UTF_8).contains(token);
            } catch (IOException e) {
              return false;
            }
          })
          .toList();
    }
  }
}
