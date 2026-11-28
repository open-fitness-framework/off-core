package org.openfitnessframework.off.core.jose;

import static org.assertj.core.api.Assertions.assertThat;
import static org.openfitnessframework.off.core.jose.JoseFixtures.*;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Source and concurrency checks for the jose packages. */
class JoseQualityTest {

  static final Path JOSE = Path.of("src/main/java/org/openfitnessframework/off/core/jose");

  static List<Path> sources() throws IOException {
    try (Stream<Path> files = Files.walk(JOSE)) {
      return files.filter(p -> p.toString().endsWith(".java")).toList();
    }
  }

  @Test
  @DisplayName("§8.1 AC-29: no network, file system, clock or global mutable state in jose")
  void noNetworkFilesClockOrGlobalState() throws IOException {
    List<Path> sources = sources();
    assertThat(sources).hasSizeGreaterThan(9);
    for (Path p : sources) {
      String s = Files.readString(p, StandardCharsets.UTF_8);
      assertThat(s)
          .as(p.toString())
          .doesNotContain("java.net.")
          .doesNotContain("java.nio.file")
          .doesNotContain("java.io.File")
          .doesNotContain("java.time.")
          .doesNotContain("currentTimeMillis")
          .doesNotContain("nanoTime")
          .doesNotContain("HttpClient")
          .doesNotContainPattern("static (?!final)[A-Za-z<>\\[\\], ]+ [a-zA-Z_]+ *(=|;)");
    }
  }

  @Test
  @DisplayName("§8.1 AC-29: test keys are marked TEST ONLY")
  void testKeysMarked() {
    for (int n = 1; n <= 2; n++) {
      assertThat(String.valueOf(keyFile(n).members().get("warning")))
          .contains("TEST ONLY – never use in production");
    }
    assertThat(new String(bytes("/keys/README.md"), StandardCharsets.UTF_8)).contains("TEST ONLY");
  }

  @Test
  @DisplayName("§8.1 AC-29: signer, verifier and lookup are thread-safe")
  void threadSafety() throws Exception {
    SoftwareSigner signer = signer();
    InMemoryKeyLookup lookup = lookup();
    ExecutorService pool = Executors.newFixedThreadPool(8);
    try {
      List<Future<Boolean>> results = new ArrayList<>();
      for (int i = 0; i < 64; i++) {
        results.add(
            pool.submit(() ->
                ReportVerifier.verify(ReportSigner.sign(a2(), KID, signer), lookup).isValid()));
      }
      for (Future<Boolean> f : results) {
        assertThat(f.get()).isTrue();
      }
    } finally {
      pool.shutdownNow();
    }
  }
}
