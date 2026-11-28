package org.openfitnessframework.off.core.resolve;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.groups.Tuple.tuple;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.openfitnessframework.off.core.OffException;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.Violation;
import org.openfitnessframework.off.core.ViolationCode;
import org.openfitnessframework.off.core.canon.Digests;
import org.openfitnessframework.off.core.model.ArtifactRef;

class LocalDirectoryResolverTest {

  static final String A = "https://example.org/a";
  static final String B = "https://example.org/b";
  static final byte[] ONE = "{\"one\":1}".getBytes(StandardCharsets.UTF_8);
  static final byte[] TWO = "{\"two\":2}".getBytes(StandardCharsets.UTF_8);

  @TempDir Path dir;

  static String hex(byte[] bytes) {
    return Digests.sha256(bytes).value();
  }

  static String entry(String id, String digest, String path) {
    return String.format(
        Locale.ROOT,
        "{\"id\":\"%s\",\"digest\":{\"algorithm\":\"sha-256\",\"value\":\"%s\"},\"path\":%s}",
        id,
        digest,
        path);
  }

  void index(String json) throws IOException {
    Files.writeString(dir.resolve("artifacts.json"), json, StandardCharsets.UTF_8);
  }

  void indexEntries(String... entries) throws IOException {
    index("{\"artifacts\":[" + String.join(",", entries) + "]}");
  }

  void file(String path, byte[] bytes) throws IOException {
    Path p = dir.resolve(path);
    Files.createDirectories(p.getParent());
    Files.write(p, bytes);
  }

  LocalDirectoryResolver open() {
    return LocalDirectoryResolver.open(dir).value();
  }

  static Resolution resolve(ArtifactResolver r, String id, byte[] bytes) {
    return VerifiedResolution.of(r).resolve(new ArtifactRef(id, Digests.sha256(bytes)));
  }

  List<org.assertj.core.groups.Tuple> violations() {
    Validation<LocalDirectoryResolver> v = LocalDirectoryResolver.open(dir);
    assertThat(v.isValid()).isFalse();
    return v.violations().stream().map(x -> tuple(x.code(), x.pointer())).toList();
  }

  // ---------------------------------------------------------------- AC-19, AC-20, AC-23

  @Test
  @DisplayName("AC-19 / AC-23: a valid index resolves by id and digest from subdirectories")
  void resolves() throws IOException {
    file("sub/one.json", ONE);
    file("two.json", TWO);
    indexEntries(entry(A, hex(ONE), "\"sub/one.json\""), entry(B, hex(TWO), "\"two.json\""));
    LocalDirectoryResolver r = open();
    Resolution one = resolve(r, A, ONE);
    assertThat(one.isVerified()).isTrue();
    assertThat(((Resolution.Verified) one).bytes()).isEqualTo(ONE);
    assertThat(resolve(r, B, TWO).isVerified()).isTrue();
    assertThat(resolve(r, A, TWO)).isInstanceOf(Resolution.NotFound.class);
    assertThat(resolve(r, "https://example.org/c", ONE)).isInstanceOf(Resolution.NotFound.class);
  }

  @Test
  @DisplayName("AC-19: the index is read once, when the resolver is created")
  void readOnce() throws IOException {
    file("one.json", ONE);
    indexEntries(entry(A, hex(ONE), "\"one.json\""));
    LocalDirectoryResolver r = open();
    index("not json at all");
    assertThat(resolve(r, A, ONE).isVerified()).isTrue();
  }

  @Test
  @DisplayName("AC-22 / AC-23: same id with different digests is valid; no fallback")
  void sameIdOtherDigest() throws IOException {
    file("one.json", ONE);
    file("two.json", TWO);
    indexEntries(entry(A, hex(ONE), "\"one.json\""), entry(A, hex(TWO), "\"two.json\""));
    LocalDirectoryResolver r = open();
    assertThat(resolve(r, A, ONE).isVerified()).isTrue();
    assertThat(resolve(r, A, TWO).isVerified()).isTrue();
    byte[] three = "3".getBytes(StandardCharsets.UTF_8);
    assertThat(resolve(r, A, three)).isInstanceOf(Resolution.NotFound.class);
  }

  @Test
  @DisplayName("EC-6: an empty artifacts array is valid; every lookup is NOT_FOUND")
  void emptyIndex() throws IOException {
    index("{\"artifacts\":[]}");
    assertThat(resolve(open(), A, ONE)).isInstanceOf(Resolution.NotFound.class);
  }

  @Test
  @DisplayName("EC-8: two ids pointing to the same path are valid; the digest decides")
  void samePath() throws IOException {
    file("one.json", ONE);
    indexEntries(entry(A, hex(ONE), "\"one.json\""), entry(B, hex(TWO), "\"one.json\""));
    LocalDirectoryResolver r = open();
    assertThat(resolve(r, A, ONE).isVerified()).isTrue();
    assertThat(resolve(r, B, TWO)).isInstanceOf(Resolution.DigestMismatch.class);
  }

  @Test
  @DisplayName("AC-20: the index must be an object with exactly artifacts")
  void indexShape() throws IOException {
    index("[]");
    assertThat(violations()).containsExactly(tuple(ViolationCode.WRONG_JSON_TYPE, ""));
    index("{}");
    assertThat(violations()).containsExactly(tuple(ViolationCode.MISSING_MEMBER, ""));
    index("{\"artifacts\":[],\"version\":1}");
    assertThat(violations()).containsExactly(tuple(ViolationCode.UNKNOWN_MEMBER, "/version"));
    index("{\"artifacts\":{}}");
    assertThat(violations()).containsExactly(tuple(ViolationCode.WRONG_JSON_TYPE, "/artifacts"));
  }

  @Test
  @DisplayName("AC-20: entries have exactly id, digest and path, all violations collected")
  void entryShape() throws IOException {
    index(
        "{\"artifacts\":[\"x\","
            + "{\"id\":\"https://example.org/a\",\"path\":\"a.json\",\"size\":3},"
            + entry("relative", hex(ONE), "\"a.json\"")
            + ","
            + entry(A, hex(ONE).toUpperCase(Locale.ROOT), "\"a.json\"")
            + ","
            + entry(A, hex(TWO), "7")
            + ","
            + "{\"id\":\"https://example.org/a\",\"digest\":\"abc\",\"path\":\"a.json\"}"
            + "]}");
    assertThat(violations())
        .containsExactly(
            tuple(ViolationCode.WRONG_JSON_TYPE, "/artifacts/0"),
            tuple(ViolationCode.MISSING_MEMBER, "/artifacts/1"),
            tuple(ViolationCode.UNKNOWN_MEMBER, "/artifacts/1/size"),
            tuple(ViolationCode.INVALID_URI, "/artifacts/2/id"),
            tuple(ViolationCode.INVALID_DIGEST, "/artifacts/3/digest/value"),
            tuple(ViolationCode.WRONG_JSON_TYPE, "/artifacts/4/path"),
            tuple(ViolationCode.WRONG_JSON_TYPE, "/artifacts/5/digest"));
  }

  // ---------------------------------------------------------------- AC-21, EC-7

  @ParameterizedTest(name = "AC-21 / EC-7: path {0} is INVALID_PATH")
  @ValueSource(
      strings = {
        "",
        "./a.json",
        "a/../b.json",
        "..",
        ".",
        "a/./b.json",
        "C:/x.json",
        "c:x.json",
        "a:b",
        "a\\\\b.json",
        "/etc/passwd",
        "a//b.json",
        "a/",
        "\\u0000a"
      })
  void invalidPath(String path) throws IOException {
    indexEntries(entry(A, hex(ONE), "\"" + path + "\""));
    assertThat(violations())
        .containsExactly(tuple(ViolationCode.INVALID_PATH, "/artifacts/0/path"));
  }

  @ParameterizedTest(name = "AC-21: path {0} is valid")
  @ValueSource(strings = {"a.json", "a/b/c.json", "..a", "a..", ".hidden", "a b.json", "ü.json"})
  void validPath(String path) throws IOException {
    indexEntries(entry(A, hex(ONE), "\"" + path + "\""));
    assertThat(LocalDirectoryResolver.open(dir).isValid()).isTrue();
  }

  // ---------------------------------------------------------------- AC-22

  @Test
  @DisplayName("AC-22: same id and same digest twice is DUPLICATE_ENTRY at the second")
  void duplicate() throws IOException {
    indexEntries(
        entry(A, hex(ONE), "\"a.json\""),
        entry(B, hex(ONE), "\"a.json\""),
        entry(A, hex(ONE), "\"b.json\""));
    assertThat(violations()).containsExactly(tuple(ViolationCode.DUPLICATE_ENTRY, "/artifacts/2"));
  }

  // ---------------------------------------------------------------- AC-24, AC-25

  @Test
  @DisplayName("AC-24: missing file is NOT_FOUND, other content is DIGEST_MISMATCH")
  void missingAndTampered() throws IOException {
    file("two.json", ONE);
    indexEntries(entry(A, hex(ONE), "\"one.json\""), entry(B, hex(TWO), "\"two.json\""));
    LocalDirectoryResolver r = open();
    Resolution missing = resolve(r, A, ONE);
    assertThat(missing).isInstanceOf(Resolution.NotFound.class);
    assertThat(((Resolution.NotFound) missing).message()).contains("one.json");
    assertThat(resolve(r, B, TWO)).isInstanceOf(Resolution.DigestMismatch.class);
  }

  @Test
  @DisplayName("AC-24: a file deleted after creation is NOT_FOUND")
  void deletedLater() throws IOException {
    file("one.json", ONE);
    indexEntries(entry(A, hex(ONE), "\"one.json\""));
    LocalDirectoryResolver r = open();
    Files.delete(dir.resolve("one.json"));
    assertThat(resolve(r, A, ONE)).isInstanceOf(Resolution.NotFound.class);
  }

  @Test
  @DisplayName("AC-25: a symbolic link to a file outside the directory is never read")
  void symlinkOutside(@TempDir Path outside) throws IOException {
    Path secret = outside.resolve("secret.json");
    Files.write(secret, ONE);
    Files.createSymbolicLink(dir.resolve("link.json"), secret);
    Files.createDirectories(dir.resolve("sub"));
    Files.createSymbolicLink(dir.resolve("sub/out"), outside);
    indexEntries(
        entry(A, hex(ONE), "\"link.json\""), entry(B, hex(ONE), "\"sub/out/secret.json\""));
    LocalDirectoryResolver r = open();
    Resolution viaFile = resolve(r, A, ONE);
    assertThat(viaFile).isInstanceOf(Resolution.NotFound.class);
    assertThat(((Resolution.NotFound) viaFile).message()).contains("outside");
    assertThat(resolve(r, B, ONE)).isInstanceOf(Resolution.NotFound.class);
  }

  @Test
  @DisplayName("AC-25: a symbolic link inside the directory is followed")
  void symlinkInside() throws IOException {
    file("data/one.json", ONE);
    Files.createSymbolicLink(dir.resolve("link.json"), dir.resolve("data/one.json"));
    indexEntries(entry(A, hex(ONE), "\"link.json\""));
    assertThat(resolve(open(), A, ONE).isVerified()).isTrue();
  }

  @Test
  @DisplayName("AC-25: a path to a directory is NOT_FOUND")
  void directoryPath() throws IOException {
    Files.createDirectories(dir.resolve("sub"));
    indexEntries(entry(A, hex(ONE), "\"sub\""));
    Resolution r = resolve(open(), A, ONE);
    assertThat(r).isInstanceOf(Resolution.NotFound.class);
    assertThat(((Resolution.NotFound) r).message()).contains("not a regular file");
  }

  @Test
  @DisplayName("AC-25: the directory itself may be reached through a symbolic link")
  void rootThroughSymlink(@TempDir Path other) throws IOException {
    file("one.json", ONE);
    indexEntries(entry(A, hex(ONE), "\"one.json\""));
    Path link = other.resolve("link");
    Files.createSymbolicLink(link, dir);
    assertThat(resolve(LocalDirectoryResolver.open(link).value(), A, ONE).isVerified()).isTrue();
  }

  @Test
  @DisplayName("AC-26 / AC-12: a file that cannot be read is an I/O error (OffException)")
  void unreadableFile() throws IOException {
    file("one.json", ONE);
    indexEntries(entry(A, hex(ONE), "\"one.json\""));
    LocalDirectoryResolver r = open();
    Path p = dir.resolve("one.json");
    Files.setPosixFilePermissions(p, java.util.Set.of());
    try {
      Assumptions.assumeFalse(Files.isReadable(p), "running with permission to read anything");
      assertThatThrownBy(() -> resolve(r, A, ONE))
          .isInstanceOf(OffException.class)
          .hasMessageContaining("one.json");
    } finally {
      Files.setPosixFilePermissions(p, PosixFilePermissions.fromString("rw-------"));
    }
  }

  // ---------------------------------------------------------------- AC-26

  @Test
  @DisplayName("AC-26: a directory without artifacts.json is an OffException")
  void noIndex() {
    assertThatThrownBy(() -> LocalDirectoryResolver.open(dir))
        .isInstanceOf(OffException.class)
        .hasMessageContaining("artifacts.json")
        .hasCauseInstanceOf(IOException.class);
  }

  @Test
  @DisplayName("AC-26: an unreadable artifacts.json (a directory) is an OffException")
  void unreadableIndex() throws IOException {
    Files.createDirectories(dir.resolve("artifacts.json"));
    assertThatThrownBy(() -> LocalDirectoryResolver.open(dir)).isInstanceOf(OffException.class);
  }

  @Test
  @DisplayName("AC-26: a missing directory or a file instead of a directory is an OffException")
  void noDirectory() throws IOException {
    assertThatThrownBy(() -> LocalDirectoryResolver.open(dir.resolve("missing")))
        .isInstanceOf(OffException.class);
    Path file = dir.resolve("file");
    Files.write(file, ONE);
    assertThatThrownBy(() -> LocalDirectoryResolver.open(file))
        .isInstanceOf(OffException.class)
        .hasMessageContaining("not a directory");
  }

  @Test
  @DisplayName("AC-26: invalid JSON in artifacts.json is a Validation with the PROJ-3 violation")
  void invalidJson() throws IOException {
    index("{\"artifacts\":[");
    assertThat(LocalDirectoryResolver.open(dir).violations())
        .extracting(Violation::code)
        .containsExactly(ViolationCode.JSON_SYNTAX);
    index("{\"artifacts\":[],\"artifacts\":[]}");
    assertThat(LocalDirectoryResolver.open(dir).violations())
        .extracting(Violation::code)
        .containsExactly(ViolationCode.DUPLICATE_MEMBER);
  }

  @Test
  @DisplayName("AC-19: an index larger than the JSON document limit is RESOURCE_LIMIT")
  void hugeIndex() throws IOException {
    byte[] huge = new byte[16 * 1024 * 1024 + 10];
    java.util.Arrays.fill(huge, (byte) ' ');
    Files.write(dir.resolve("artifacts.json"), huge);
    assertThat(LocalDirectoryResolver.open(dir).violations())
        .extracting(Violation::code)
        .containsExactly(ViolationCode.RESOURCE_LIMIT);
  }

  @Test
  @DisplayName("AC-23: lookup reports the missing entry with a reason")
  void missingEntryReason() throws IOException {
    index("{\"artifacts\":[]}");
    ArtifactResolver.Lookup lookup = open().lookup(new ArtifactRef(A, Digests.sha256(ONE)));
    assertThat(((ArtifactResolver.Missing) lookup).reason()).contains(A).contains("artifacts.json");
  }
}
