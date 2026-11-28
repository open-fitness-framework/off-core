package org.openfitnessframework.off.core.resolve;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.openfitnessframework.off.core.canon.Digests;
import org.openfitnessframework.off.core.model.ArtifactRef;

class InMemoryResolverTest {

  static final String A = "https://example.org/a";
  static final String B = "https://example.org/b";
  static final byte[] ONE = "one".getBytes(StandardCharsets.UTF_8);
  static final byte[] TWO = "two".getBytes(StandardCharsets.UTF_8);

  static Resolution resolve(InMemoryResolver r, String id, byte[] bytes) {
    return VerifiedResolution.of(r).resolve(new ArtifactRef(id, Digests.sha256(bytes)));
  }

  @Test
  @DisplayName("§4.3 AC-17: bytes are found for exactly their id and digest")
  void exactIdAndDigest() {
    InMemoryResolver r = InMemoryResolver.builder().add(A, ONE).build();
    Resolution found = resolve(r, A, ONE);
    assertThat(found.isVerified()).isTrue();
    assertThat(((Resolution.Verified) found).bytes()).isEqualTo(ONE);
    assertThat(resolve(r, B, ONE)).isInstanceOf(Resolution.NotFound.class);
    assertThat(resolve(r, A, TWO)).isInstanceOf(Resolution.NotFound.class);
  }

  @Test
  @DisplayName("§4.3 AC-17: the same id with two contents keeps both")
  void sameIdTwoContents() {
    InMemoryResolver r = InMemoryResolver.builder().add(A, ONE).add(A, TWO).add(A, ONE).build();
    assertThat(resolve(r, A, ONE).isVerified()).isTrue();
    assertThat(resolve(r, A, TWO).isVerified()).isTrue();
  }

  @Test
  @DisplayName("§4.3 AC-18: immutable after build; input bytes are copied")
  void immutable() {
    byte[] input = ONE.clone();
    InMemoryResolver.Builder builder = InMemoryResolver.builder().add(A, input);
    InMemoryResolver r = builder.build();
    input[0] = 'X';
    builder.add(B, TWO);
    assertThat(resolve(r, A, ONE).isVerified()).isTrue();
    assertThat(resolve(r, B, TWO)).isInstanceOf(Resolution.NotFound.class);
    assertThat(resolve(builder.build(), B, TWO).isVerified()).isTrue();
  }

  @Test
  @DisplayName("§4.3 AC-17: an id that is not an absolute URI is a programming error")
  void invalidId() {
    assertThatThrownBy(() -> InMemoryResolver.builder().add("relative", ONE))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("§4.3 AC-17: lookup answers missing with a reason")
  void missingReason() {
    ArtifactResolver.Lookup lookup =
        InMemoryResolver.builder().build().lookup(new ArtifactRef(A, Digests.sha256(ONE)));
    assertThat(lookup).isInstanceOf(ArtifactResolver.Missing.class);
    assertThat(((ArtifactResolver.Missing) lookup).reason()).contains(A);
  }
}
