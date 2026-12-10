package org.openfitnessframework.off.core.memory;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The memory gate (PROJ-18 AC-12, AC-13): one evaluation of 250 to 256 MiB of resolved bytes
 * completes in a fresh JVM with a 600 MB heap ({@code -Xmx600m}, the JDK's default garbage
 * collector, no other memory option). The set is generated at test time in this JVM and written to
 * a temporary folder; the child JVM ({@link GateMain}) loads only that folder. A child that does
 * not return within 10 minutes is stopped and fails as "did not complete".
 *
 * <p>Runs as an integration test (Failsafe) once per {@code ./mvnw -B verify}; it needs about 1 GB
 * of free memory for the child JVM.
 */
class MemoryGateIT {

  static final String HEAP = "-Xmx600m";
  static final long TIME_LIMIT_MINUTES = 10;
  static final long MIN_TOTAL = 250L * 1024 * 1024;
  static final long MAX_TOTAL = 256L * 1024 * 1024;

  @Test
  @DisplayName("AC-12: L100 (large details, every record used) completes in a 600 MB heap")
  void l100(@TempDir Path dir) throws Exception {
    gate("L100", GateSets.Shape.L, dir);
  }

  @Test
  @DisplayName("AC-13: M10 (many records, every tenth used) completes in a 600 MB heap")
  void m10(@TempDir Path dir) throws Exception {
    gate("M10", GateSets.Shape.M, dir);
  }

  private static void gate(String set, GateSets.Shape shape, Path dir) throws Exception {
    long total = GateSets.write(shape, dir);
    assertThat(total).as("resolved bytes of %s", set).isBetween(MIN_TOTAL, MAX_TOTAL);

    Path log = dir.resolve("child.log");
    List<String> command = new ArrayList<>();
    command.add(Path.of(System.getProperty("java.home"), "bin", "java").toString());
    command.add(HEAP);
    command.add("-cp");
    command.add(classPath());
    command.add(GateMain.class.getName());
    command.add(dir.toString());
    Process child =
        new ProcessBuilder(command).redirectErrorStream(true).redirectOutput(log.toFile()).start();
    long start = System.nanoTime();
    boolean finished = child.waitFor(TIME_LIMIT_MINUTES, TimeUnit.MINUTES);
    if (!finished) {
      child.destroyForcibly().waitFor();
    }
    long seconds = (System.nanoTime() - start) / 1_000_000_000;
    String output = Files.readString(log, StandardCharsets.UTF_8);
    System.out.println(
        "[memory gate] " + set + " " + HEAP + " " + seconds + " s: " + output.strip());
    assertThat(finished)
        .as(
            "%s did not complete: no result within the time limit of %d minutes",
            set, TIME_LIMIT_MINUTES)
        .isTrue();
    assertThat(output).as("%s: no OutOfMemoryError", set).doesNotContain("OutOfMemoryError");
    assertThat(child.exitValue()).as("%s: exit code of the child JVM\n%s", set, output).isZero();
    assertThat(output)
        .as("%s: expected decision", set)
        .contains("GATE status=completed result=FIT inventory=" + GateSets.REPORTS + " ");
  }

  /** The test class path of this JVM, module path included if Failsafe uses one. */
  private static String classPath() {
    List<String> parts = new ArrayList<>();
    for (String key : List.of("jdk.module.path", "java.class.path")) {
      String value = System.getProperty(key);
      if (value != null && !value.isBlank()) {
        parts.add(value);
      }
    }
    return String.join(File.pathSeparator, parts);
  }
}
