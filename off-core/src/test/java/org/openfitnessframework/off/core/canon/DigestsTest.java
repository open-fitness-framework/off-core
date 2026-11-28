package org.openfitnessframework.off.core.canon;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.Violation;
import org.openfitnessframework.off.core.ViolationCode;
import org.openfitnessframework.off.core.model.ArtifactRef;
import org.openfitnessframework.off.core.model.Digest;

class DigestsTest {

  static final String EMPTY = "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855";
  static final String ABC = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";

  static byte[] utf8(String s) {
    return s.getBytes(StandardCharsets.UTF_8);
  }

  @Test
  @DisplayName("§4.3 AC-7: SHA-256 of the empty byte sequence")
  void empty() {
    assertThat(Digests.sha256(new byte[0])).isEqualTo(new Digest("sha-256", EMPTY));
  }

  @Test
  @DisplayName("§4.3 AC-7: SHA-256 of exactly the bytes, lowercase hexadecimal")
  void abc() {
    Digest d = Digests.sha256(utf8("abc"));
    assertThat(d.algorithm()).isEqualTo("sha-256");
    assertThat(d.value()).isEqualTo(ABC).hasSize(64).matches("[0-9a-f]{64}");
    assertThat(Digests.sha256(utf8("abc\n")).value()).isNotEqualTo(ABC);
    byte[] all = new byte[256];
    for (int i = 0; i < all.length; i++) {
      all[i] = (byte) i;
    }
    assertThat(Digests.sha256(all).value())
        .isEqualTo("40aff2e9d2d8922e47afd4648e6967497158785fbd1da870e7110266bf944880");
  }

  @Test
  @DisplayName("§4.3 AC-8: matching bytes verify; the id is not checked")
  void verifyMatch() {
    byte[] bytes = utf8("abc");
    ArtifactRef ref = new ArtifactRef("urn:example:anything", new Digest("sha-256", ABC));
    Validation<byte[]> result = Digests.verify(ref, bytes);
    assertThat(result.isValid()).isTrue();
    assertThat(result.value()).isSameAs(bytes);
  }

  @Test
  @DisplayName("§4.3 AC-8: other bytes are DIGEST_MISMATCH naming expected and actual digest")
  void verifyMismatch() {
    ArtifactRef ref = new ArtifactRef("https://example.org/x", new Digest("sha-256", ABC));
    Validation<byte[]> result = Digests.verify(ref, new byte[0]);
    assertThat(result.isValid()).isFalse();
    Violation v = result.violations().get(0);
    assertThat(result.violations()).hasSize(1);
    assertThat(v.code()).isEqualTo(ViolationCode.DIGEST_MISMATCH);
    assertThat(v.pointer()).isEmpty();
    assertThat(v.message()).contains(ABC).contains(EMPTY);
  }

  @Test
  @DisplayName("§4.3 EC-5: zero bytes verify against the empty-input digest")
  void emptyVerifies() {
    ArtifactRef ref = new ArtifactRef("https://example.org/e", new Digest("sha-256", EMPTY));
    assertThat(Digests.verify(ref, new byte[0]).isValid()).isTrue();
  }

  @Test
  @DisplayName("§4.3 AC-9: byte digests, not JCS digests: a pretty-printed copy differs")
  void prettyPrintedDiffers() {
    byte[] compact = utf8("{\"a\":1,\"b\":[1,2]}");
    byte[] pretty = utf8("{\n  \"a\": 1,\n  \"b\": [1, 2]\n}\n");
    assertThat(Digests.sha256(compact)).isNotEqualTo(Digests.sha256(pretty));
    ArtifactRef ref = new ArtifactRef("https://example.org/p", Digests.sha256(compact));
    assertThat(Digests.verify(ref, pretty).violations())
        .extracting(Violation::code)
        .containsExactly(ViolationCode.DIGEST_MISMATCH);
  }
}
