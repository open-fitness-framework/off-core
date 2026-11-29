package org.openfitnessframework.off.conformance;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The runnable JAR through the launcher script, in a child process (AC-1, AC-2, AC-3). */
class LauncherIT {

  @TempDir Path tmp;

  private record Result(int exit, String stdout, String stderr) {}

  private Result launch(String... args) throws IOException, InterruptedException {
    List<String> command = new ArrayList<>();
    command.add(Objects.requireNonNull(System.getProperty("adapter.launcher"), "adapter.launcher"));
    command.addAll(List.of(args));
    ProcessBuilder builder = new ProcessBuilder(command);
    builder
        .environment()
        .put("OFF_ADAPTER_JAR", Objects.requireNonNull(System.getProperty("adapter.jar")));
    builder.environment().put("JAVA_HOME", System.getProperty("java.home"));
    Path stdout = tmp.resolve("stdout");
    Path stderr = tmp.resolve("stderr");
    builder.redirectOutput(stdout.toFile()).redirectError(stderr.toFile());
    int exit = builder.start().waitFor();
    return new Result(
        exit,
        Files.readString(stdout, StandardCharsets.UTF_8),
        Files.readString(stderr, StandardCharsets.UTF_8));
  }

  @Test
  @DisplayName("AC-1, AC-20: the launcher runs every sample case with the runnable JAR")
  void sampleCases() throws Exception {
    for (String name :
        List.of(
            "evaluate-appendix-a",
            "verify-valid",
            "verify-tampered",
            "verify-alg-none",
            "validate-profile-valid",
            "validate-profile-invalid",
            "validate-credential-as-report")) {
      Path out = tmp.resolve(name + ".json");
      Result result =
          launch(
              SampleCasesTest.command(name),
              "--case",
              Cases.sample(name).toString(),
              "--out",
              out.toString());
      assertThat(result.exit()).as(name + ": " + result.stderr()).isZero();
      assertThat(result.stdout()).as(name).isEmpty();
      assertThat(result.stderr()).as(name).isEmpty();
      assertThat(Files.readAllBytes(out)).as(name).isEqualTo(Cases.expected(name));
    }
  }

  @Test
  @DisplayName("AC-1, AC-15: sign through the launcher writes a JWS")
  void sign() throws Exception {
    Path out = tmp.resolve("report.jwt");
    Result result =
        launch(
            "sign", "--case", Cases.sample("sign-appendix-a").toString(), "--out", out.toString());
    assertThat(result.exit()).as(result.stderr()).isZero();
    assertThat(Files.readString(out, StandardCharsets.US_ASCII)).matches("[^.]+\\.[^.]+\\.[^.]+");
  }

  @Test
  @DisplayName("AC-1, AC-19: info through the launcher")
  void info() throws Exception {
    Path out = tmp.resolve("info.json");
    Result result = launch("info", "--out", out.toString());
    assertThat(result.exit()).isZero();
    assertThat(result.stdout()).isEmpty();
    assertThat(Files.readString(out, StandardCharsets.UTF_8)).contains("\"name\":\"off-core\"");
  }

  @Test
  @DisplayName("AC-3: a usage error through the launcher exits with 2 and writes no file")
  void usage() throws Exception {
    Path out = tmp.resolve("x.json");
    Result result = launch("info", "--case", "x", "--out", out.toString());
    assertThat(result.exit()).isEqualTo(2);
    assertThat(result.stdout()).isEmpty();
    assertThat(result.stderr()).contains("usage error");
    assertThat(out).doesNotExist();
  }
}
