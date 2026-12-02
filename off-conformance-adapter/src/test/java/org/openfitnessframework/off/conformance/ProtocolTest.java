package org.openfitnessframework.off.conformance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assumptions.assumeThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Process protocol: commands, options, exit codes, result file, case reading (AC-2 – AC-8). */
class ProtocolTest {

  @TempDir Path tmp;

  private Path out() {
    return tmp.resolve("result.json");
  }

  private void assertUsage(Cases.Run run, String stderr) {
    assertThat(run.exit()).as(run.stderr()).isEqualTo(Adapter.EXIT_USAGE);
    assertThat(run.written()).isFalse();
    assertThat(run.stdout()).isEmpty();
    assertThat(run.stderr()).contains(stderr);
  }

  @Test
  @DisplayName("AC-19, AC-2: info writes the info document and exits 0, stdout stays empty")
  void info() {
    Cases.Run run = Cases.run(out(), "info", "--out", out().toString());
    assertThat(run.exit()).isZero();
    assertThat(run.stdout()).isEmpty();
    assertThat(run.stderr()).isEmpty();
    assertThat(run.text())
        .isEqualTo(
            "{\"classes\":[\"core-evaluator\",\"core-verifier\",\"core-validator\",\"core-issuer\"],"
                + "\"extensions\":[],\"genericSupport\":\"case-declared\",\"name\":\"off-core\","
                + "\"protocolVersion\":1,\"specVersion\":\"0.3-draft\",\"supportedDefinitions\":[{\"digest\":"
                + "{\"algorithm\":\"sha-256\",\"value\":"
                + "\"9e2efca934af8ac63cd33de17381b3641b0ef24031fb6eeb06e216d3099e282d\"},"
                + "\"id\":\"https://defs.example.org/off/attribute-completeness/1.0\"}],"
                + "\"version\":\""
                + AdapterVersion.VERSION
                + "\"}");
  }

  @Test
  @DisplayName("AC-6: info --pretty is indented and ends without a newline")
  void infoPretty() {
    Cases.Run run = Cases.run(out(), "info", "--pretty", "--out", out().toString());
    assertThat(run.exit()).isZero();
    assertThat(run.text())
        .startsWith("{\n  \"classes\": [\n    \"core-evaluator\",")
        .endsWith("\n}");
    assertThat(run.text()).contains("\"extensions\": [],");
  }

  @Test
  @DisplayName("AC-3: no command is a usage error")
  void noCommand() {
    assertUsage(Cases.run(out()), "missing command");
  }

  @Test
  @DisplayName("AC-3: an unknown command is a usage error")
  void unknownCommand() {
    assertUsage(Cases.run(out(), "judge", "--out", out().toString()), "usage error");
  }

  @Test
  @DisplayName("AC-3: a missing --out is a usage error")
  void missingOut() {
    assertUsage(
        Cases.run(out(), "verify", "--case", Cases.sample("verify-valid").toString()), "--out");
  }

  @Test
  @DisplayName("AC-3: a missing --case is a usage error")
  void missingCase() {
    assertUsage(Cases.run(out(), "verify", "--out", out().toString()), "--case");
  }

  @Test
  @DisplayName("AC-3: an extra option or argument is a usage error")
  void extraOption() {
    String dir = Cases.sample("verify-valid").toString();
    assertUsage(
        Cases.run(out(), "verify", "--case", dir, "--out", out().toString(), "--fast"), "--fast");
    assertUsage(
        Cases.run(out(), "verify", "--case", dir, "--out", out().toString(), "extra"), "extra");
    assertUsage(
        Cases.run(out(), "verify", "--case", dir, "--case", dir, "--out", out().toString()),
        "--case");
  }

  @Test
  @DisplayName("EC-8: info with --case is a usage error")
  void infoWithCase() {
    assertUsage(Cases.run(out(), "info", "--case", "x", "--out", out().toString()), "--case");
  }

  @Test
  @DisplayName("AC-5: @-files are not expanded (nothing outside the case is read)")
  void noAtFiles() throws IOException {
    Path args = tmp.resolve("args");
    Files.writeString(args, "info --out " + out());
    assertUsage(Cases.run(out(), "@" + args), "usage error");
  }

  @Test
  @DisplayName("AC-3: a missing case directory is exit 2")
  void missingCaseDirectory() {
    assertUsage(Cases.command("verify", tmp.resolve("nope"), out()), "case directory");
  }

  @Test
  @DisplayName("AC-3: a missing case.json is exit 2")
  void missingCaseJson() throws IOException {
    Path dir = Files.createDirectories(tmp.resolve("case"));
    assertUsage(Cases.command("verify", dir, out()), "case.json is missing");
  }

  @Test
  @DisplayName("AC-5: a case.json linking outside the case directory is exit 2")
  void caseJsonOutside() throws IOException {
    Path outside = tmp.resolve("outside.json");
    Cases.write(outside, "{\"inputs\":{}}");
    Path dir = Files.createDirectories(tmp.resolve("case"));
    Files.createSymbolicLink(dir.resolve("case.json"), outside);
    assertUsage(Cases.command("verify", dir, out()), "outside the case directory");
  }

  @ParameterizedTest(name = "AC-7: case.json {0} is exit 2")
  @ValueSource(strings = {"{", "[]", "{\"inputs\":[]}", "{\"id\":\"x\"}", "{\"a\":1,\"a\":2}"})
  void invalidCaseJson(String text) throws IOException {
    Path dir = Files.createDirectories(tmp.resolve("case"));
    Cases.write(dir.resolve("case.json"), text);
    assertUsage(Cases.command("verify", dir, out()), "case.json");
  }

  @Test
  @DisplayName("AC-3: a missing inputs member is exit 2")
  void missingInput() {
    Path dir = new Cases.Builder(tmp.resolve("case")).build();
    assertUsage(Cases.command("verify", dir, out()), "/inputs/report is missing");
  }

  @Test
  @DisplayName("AC-8: an input of the wrong type is exit 2")
  void wrongInputType() {
    Cases.Builder builder = new Cases.Builder(tmp.resolve("case"));
    builder.input("report", "\"report.jwt\"");
    assertUsage(Cases.command("verify", builder.build(), out()), "/inputs/report");
  }

  @Test
  @DisplayName("AC-3: an input ArtifactRef not in the index is exit 2")
  void inputNotInIndex() {
    Path dir = Cases.copy("verify-valid", tmp.resolve("case"));
    Cases.write(
        dir.resolve("case.json"),
        "{\"inputs\":{\"report\":"
            + Cases.ref(Cases.REPORT_ID, "00".repeat(32))
            + ",\"trustPolicy\":"
            + Cases.ref(Cases.POLICY_ID, Cases.sampleFile("verify-valid", "trust-policy.json"))
            + "}}");
    assertUsage(Cases.command("verify", dir, out()), "/inputs/report");
  }

  @Test
  @DisplayName("AC-3: an input file failing its digest is exit 2")
  void inputDigestMismatch() {
    Path dir = Cases.copy("verify-valid", tmp.resolve("case"));
    Cases.write(dir.resolve("report.jwt"), "changed");
    assertUsage(Cases.command("verify", dir, out()), "/inputs/report");
  }

  @Test
  @DisplayName("AC-3: a missing or invalid index is exit 2")
  void invalidIndex() throws IOException {
    Path dir = Cases.copy("verify-valid", tmp.resolve("case"));
    Files.delete(dir.resolve("artifacts.json"));
    assertUsage(Cases.command("verify", dir, out()), "artifacts.json");
    Cases.write(dir.resolve("artifacts.json"), "{\"artifacts\":[{\"id\":\"x\"}]}");
    assertUsage(Cases.command("verify", dir, out()), "artifacts.json is invalid");
  }

  @Test
  @DisplayName("AC-7: inputs.artifacts names the index in a subfolder")
  void indexInSubfolder() {
    Cases.Builder builder = new Cases.Builder(tmp.resolve("case/shared"));
    String report = builder.addSample("verify-valid", Cases.REPORT_ID, "report.jwt");
    String policy = builder.addSample("verify-valid", Cases.POLICY_ID, "trust-policy.json");
    builder.build();
    Cases.write(
        tmp.resolve("case/case.json"),
        "{\"inputs\":{\"artifacts\":\"shared/artifacts.json\",\"report\":"
            + report
            + ",\"trustPolicy\":"
            + policy
            + "},\"expected\":{\"ignored\":true}}");
    Cases.Run run = Cases.command("verify", tmp.resolve("case"), out());
    assertThat(run.exit()).as(run.stderr()).isZero();
    assertThat(run.text()).isEqualTo("{\"accepted\":true}");
  }

  @ParameterizedTest(name = "AC-7: inputs.artifacts {0} is exit 2")
  @ValueSource(
      strings = {
        "\"index.json\"",
        "\"../artifacts.json\"",
        "\"/artifacts.json\"",
        "\"a//artifacts.json\"",
        "\"a\\\\artifacts.json\"",
        "\"c:artifacts.json\"",
        "\"missing/artifacts.json\"",
        "1"
      })
  void invalidIndexPath(String json) {
    Path dir = Cases.copy("verify-valid", tmp.resolve("case"));
    String caseJson = new String(Cases.sampleFile("verify-valid", "case.json"), UTF8);
    Cases.write(
        dir.resolve("case.json"),
        caseJson.replace("\"inputs\": {", "\"inputs\": {\"artifacts\": " + json + ","));
    assertUsage(Cases.command("verify", dir, out()), "artifacts");
  }

  @Test
  @DisplayName("EC-1: --out in a directory that does not exist is exit 2")
  void outDirectoryMissing() {
    Path out = tmp.resolve("missing/result.json");
    Cases.Run run = Cases.command("verify", Cases.sample("verify-valid"), out);
    assertUsage(run, "--out");
  }

  @Test
  @DisplayName("EC-1: --out naming a directory is exit 2")
  void outIsDirectory() {
    Cases.Run run = Cases.run(tmp, "info", "--out", tmp.toString());
    assertThat(run.exit()).isEqualTo(Adapter.EXIT_USAGE);
    assertThat(run.stderr()).contains("--out is a directory");
  }

  @Test
  @DisplayName("EC-2: --out inside the case directory is allowed and overwritten")
  void outInsideCase() {
    Path dir = Cases.copy("verify-valid", tmp.resolve("case"));
    Path out = dir.resolve("result.json");
    Cases.write(out, "old content that is longer than the result");
    Cases.Run run = Cases.command("verify", dir, out);
    assertThat(run.exit()).isZero();
    assertThat(run.text()).isEqualTo("{\"accepted\":true}");
  }

  @Test
  @DisplayName("AC-4: an unreadable input file is an internal error: exit 3, no result, no trace")
  void internalError() throws IOException {
    Path dir = Cases.copy("verify-valid", tmp.resolve("case"));
    Path report = dir.resolve("report.jwt");
    Files.setPosixFilePermissions(report, PosixFilePermissions.fromString("---------"));
    assumeThat(Files.isReadable(report)).as("not running as root").isFalse();
    Cases.Run run = Cases.command("verify", dir, out());
    assertThat(run.exit()).isEqualTo(Adapter.EXIT_INTERNAL);
    assertThat(run.written()).isFalse();
    assertThat(run.stdout()).isEmpty();
    assertThat(run.stderr()).contains("internal error: ").doesNotContain("\tat ");
  }

  @Test
  @DisplayName("AC-4: a result that cannot be written is exit 3 and leaves no file")
  void writeFailure() throws IOException {
    Path dir = Files.createDirectories(tmp.resolve("readonly"));
    Files.setPosixFilePermissions(dir, PosixFilePermissions.fromString("r-xr-xr-x"));
    try {
      assumeThat(Files.isWritable(dir)).as("not running as root").isFalse();
      Path out = dir.resolve("result.json");
      Cases.Run run = Cases.run(out, "info", "--out", out.toString());
      assertThat(run.exit()).isEqualTo(Adapter.EXIT_INTERNAL);
      assertThat(run.written()).isFalse();
      assertThat(run.stderr()).contains("AccessDeniedException");
    } finally {
      Files.setPosixFilePermissions(dir, PosixFilePermissions.fromString("rwxr-xr-x"));
    }
  }

  @Test
  @DisplayName("AC-4: an existing --out file that cannot be opened is exit 3 and kept unchanged")
  void existingReadOnlyOut() throws IOException {
    Path out = out();
    Cases.write(out, "x");
    Files.setPosixFilePermissions(out, PosixFilePermissions.fromString("r--r--r--"));
    try {
      assumeThat(Files.isWritable(out)).as("not running as root").isFalse();
      Cases.Run run = Cases.run(out, "info", "--out", out.toString());
      assertThat(run.exit()).isEqualTo(Adapter.EXIT_INTERNAL);
      assertThat(run.stderr()).contains("AccessDeniedException");
      assertThat(run.text()).isEqualTo("x");
    } finally {
      Files.setPosixFilePermissions(out, PosixFilePermissions.fromString("rw-r--r--"));
    }
  }

  @Test
  @DisplayName("AC-2: every case command writes exactly one result file")
  void oneFile() throws IOException {
    Path dir = Cases.copy("verify-valid", tmp.resolve("case"));
    Path outDir = Files.createDirectories(tmp.resolve("out"));
    List<Path> before;
    try (var files = Files.walk(dir)) {
      before = files.sorted().toList();
    }
    Cases.Run run = Cases.command("verify", dir, outDir.resolve("r.json"));
    assertThat(run.exit()).isZero();
    try (var files = Files.walk(outDir)) {
      assertThat(files.filter(Files::isRegularFile).toList())
          .containsExactly(outDir.resolve("r.json"));
    }
    try (var files = Files.walk(dir)) {
      assertThat(files.sorted().toList()).isEqualTo(before);
    }
  }

  private static final java.nio.charset.Charset UTF8 = StandardCharsets.UTF_8;
}
