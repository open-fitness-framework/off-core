package org.openfitnessframework.off.core.resolve;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.openfitnessframework.off.core.OffException;
import org.openfitnessframework.off.core.canon.Digests;
import org.openfitnessframework.off.core.model.ArtifactRef;

class ContentAddressedResolverTest {

  static final byte[] ONE = "{\"one\":1}".getBytes(StandardCharsets.UTF_8);
  static final byte[] TWO = "{\"two\":2}".getBytes(StandardCharsets.UTF_8);

  @TempDir Path dir;

  void store(String name, byte[] bytes) throws IOException {
    Files.createDirectories(dir.resolve("sha-256"));
    Files.write(dir.resolve("sha-256").resolve(name), bytes);
  }

  Resolution resolve(String id, byte[] bytes) {
    return VerifiedResolution.of(ContentAddressedResolver.open(dir))
        .resolve(new ArtifactRef(id, Digests.sha256(bytes)));
  }

  @Test
  @DisplayName("AC-27: sha-256/<digest> is read independent of the id")
  void byDigest() throws IOException {
    store(Digests.sha256(ONE).value(), ONE);
    Resolution a = resolve("https://example.org/a", ONE);
    assertThat(a.isVerified()).isTrue();
    assertThat(((Resolution.Verified) a).bytes()).isEqualTo(ONE);
    assertThat(resolve("urn:anything", ONE).isVerified()).isTrue();
  }

  @Test
  @DisplayName("AC-27: missing file is NOT_FOUND, other content is DIGEST_MISMATCH")
  void missingAndTampered() throws IOException {
    assertThat(resolve("https://example.org/a", ONE)).isInstanceOf(Resolution.NotFound.class);
    store(Digests.sha256(TWO).value(), ONE);
    assertThat(resolve("https://example.org/a", TWO)).isInstanceOf(Resolution.DigestMismatch.class);
  }

  @Test
  @DisplayName("EC-9: a file name in uppercase hex is not found")
  void uppercaseName() throws IOException {
    store(Digests.sha256(ONE).value().toUpperCase(Locale.ROOT), ONE);
    assertThat(resolve("https://example.org/a", ONE)).isInstanceOf(Resolution.NotFound.class);
  }

  @Test
  @DisplayName("AC-28: a symbolic link under sha-256/ that points outside is not read")
  void symlinkOutside(@TempDir Path outside) throws IOException {
    Path secret = outside.resolve("secret");
    Files.write(secret, ONE);
    Files.createDirectories(dir.resolve("sha-256"));
    Files.createSymbolicLink(dir.resolve("sha-256").resolve(Digests.sha256(ONE).value()), secret);
    Resolution r = resolve("https://example.org/a", ONE);
    assertThat(r).isInstanceOf(Resolution.NotFound.class);
    assertThat(((Resolution.NotFound) r).message()).contains("outside");
  }

  @Test
  @DisplayName("AC-28: sha-256/ itself linked outside is not read")
  void subdirectoryLinkedOutside(@TempDir Path outside) throws IOException {
    Files.write(outside.resolve(Digests.sha256(ONE).value()), ONE);
    Files.createSymbolicLink(dir.resolve("sha-256"), outside);
    assertThat(resolve("https://example.org/a", ONE)).isInstanceOf(Resolution.NotFound.class);
  }

  @Test
  @DisplayName("AC-28: a symbolic link inside the directory is followed")
  void symlinkInside() throws IOException {
    Files.write(dir.resolve("blob"), ONE);
    Files.createDirectories(dir.resolve("sha-256"));
    Files.createSymbolicLink(
        dir.resolve("sha-256").resolve(Digests.sha256(ONE).value()), dir.resolve("blob"));
    assertThat(resolve("https://example.org/a", ONE).isVerified()).isTrue();
  }

  @Test
  @DisplayName("AC-27: a missing directory is an OffException")
  void missingDirectory() {
    assertThatThrownBy(() -> ContentAddressedResolver.open(dir.resolve("missing")))
        .isInstanceOf(OffException.class);
  }
}
