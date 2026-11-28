package org.openfitnessframework.off.core.jose;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.openfitnessframework.off.core.jose.JoseFixtures.*;

import java.nio.charset.StandardCharsets;
import java.security.interfaces.ECPublicKey;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.openfitnessframework.off.core.canon.Jcs;
import org.openfitnessframework.off.core.jose.internal.P256;

class ReportSignerTest {

  @Test
  @DisplayName("§8.1 AC-1: signing gives a compact JWS of three base64url parts without padding")
  void compactSerialization() {
    byte[] jws = signedA2();
    String text = ascii(jws);
    assertThat(text).matches("[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+");
    assertThat(new String(jws, StandardCharsets.US_ASCII).getBytes(StandardCharsets.US_ASCII))
        .isEqualTo(jws);
    assertThat(unb64(parts(jws)[2])).hasSize(64);
  }

  @Test
  @DisplayName("§6.1 / §8.1 AC-2: header and payload are exactly the JCS bytes, no vc wrapper")
  void jcsHeaderAndPayload() {
    byte[] jws = signedA2();
    assertThat(new String(unb64(parts(jws)[0]), StandardCharsets.UTF_8))
        .isEqualTo("{\"alg\":\"ES256\",\"cty\":\"vc\",\"kid\":\"" + KID + "\",\"typ\":\"vc+jwt\"}");
    byte[] payload = unb64(parts(jws)[1]);
    assertThat(payload).isEqualTo(Jcs.write(a2()).value());
    String json = new String(payload, StandardCharsets.UTF_8);
    assertThat(json).startsWith("{\"@context\":").doesNotContain("\"vc\":{");
    assertThat(json).doesNotContain("\"iss\":").doesNotContain("\"exp\":");
  }

  @ParameterizedTest(name = "§8.1 AC-3: kid \"{0}\" is not an HTTPS URI")
  @ValueSource(
      strings = {"", "key-1", "http://validator.example/k", "urn:example:k", "https://u@h/k"})
  void kidMustBeHttps(String kid) {
    AtomicBoolean called = new AtomicBoolean();
    Signer spy =
        new Signer() {
          @Override
          public ECPublicKey publicKey() {
            called.set(true);
            return signer().publicKey();
          }

          @Override
          public byte[] sign(byte[] input) {
            called.set(true);
            return signer().sign(input);
          }
        };
    assertThatThrownBy(() -> ReportSigner.sign(a2(), kid, spy))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("kid");
    assertThat(called).isFalse();
  }

  @Test
  @DisplayName("§8.1 AC-4: a signer whose signature belongs to another key is rejected")
  void wrongKeySigner() {
    SoftwareSigner one = signer(1);
    SoftwareSigner two = signer(2);
    Signer mismatched = fake(two.publicKey(), one::sign);
    assertThatThrownBy(() -> ReportSigner.sign(a2(), KID, mismatched))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("does not verify with its own public key");
  }

  @Test
  @DisplayName("§8.1 AC-4: a signer returning a DER signature is rejected")
  void derSigner() throws Exception {
    Signer der =
        fake(
            signer().publicKey(),
            input ->
                com.nimbusds.jose.crypto.impl.ECDSA.transcodeSignatureToDER(signer().sign(input)));
    assertThatThrownBy(() -> ReportSigner.sign(a2(), KID, der))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("64 bytes");
  }

  @Test
  @DisplayName("§8.1 AC-4: wrong signature length, garbage and a non-P-256 key are rejected")
  void brokenSigners() throws Exception {
    assertThatThrownBy(
            () -> ReportSigner.sign(a2(), KID, fake(signer().publicKey(), i -> new byte[63])))
        .isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(
            () -> ReportSigner.sign(a2(), KID, fake(signer().publicKey(), i -> new byte[64])))
        .isInstanceOf(IllegalStateException.class);
    java.security.KeyPairGenerator g = java.security.KeyPairGenerator.getInstance("EC");
    g.initialize(new java.security.spec.ECGenParameterSpec("secp384r1"));
    ECPublicKey p384 = (ECPublicKey) g.generateKeyPair().getPublic();
    assertThatThrownBy(() -> ReportSigner.sign(a2(), KID, fake(p384, signer()::sign)))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("P-256");
  }

  @Test
  @DisplayName("§8.1 AC-5: signing twice gives identical header and payload, both verify")
  void deterministicHeaderAndPayload() {
    byte[] a = signedA2();
    byte[] b = signedA2();
    assertThat(parts(a)[0]).isEqualTo(parts(b)[0]);
    assertThat(parts(a)[1]).isEqualTo(parts(b)[1]);
    assertThat(ReportVerifier.verify(a, lookup()).isValid()).isTrue();
    assertThat(ReportVerifier.verify(b, lookup()).isValid()).isTrue();
  }

  @Test
  @DisplayName("§8.1 AC-6: the media type application/vc+jwt is a constant")
  void mediaType() {
    assertThat(ReportSigner.MEDIA_TYPE).isEqualTo("application/vc+jwt");
    assertThat(ReportSigner.TYP).isEqualTo("vc+jwt");
    assertThat(ReportSigner.CTY).isEqualTo("vc");
    assertThat(ReportSigner.ALG).isEqualTo("ES256");
  }

  @Test
  @DisplayName("§6.1 / §8.1 AC-28: Appendix A.2 signed with a test key verifies and round-trips")
  void appendixA2() {
    byte[] jws = ReportSigner.sign(a2(), KID, signer());
    var result = ReportVerifier.verify(jws, lookup());
    assertThat(result.isValid()).as(result.violations().toString()).isTrue();
    assertThat(result.value().credential()).isEqualTo(a2());
    assertThat(result.value().kid()).isEqualTo(KID);
    assertThat(result.value().key()).isEqualTo(signer().p256PublicKey());
    assertThat(P256.SIGNATURE_BYTES).isEqualTo(64);
  }

  interface SignFunction {
    byte[] sign(byte[] input) throws Exception;
  }

  static Signer fake(ECPublicKey key, SignFunction function) {
    return new Signer() {
      @Override
      public ECPublicKey publicKey() {
        return key;
      }

      @Override
      public byte[] sign(byte[] input) {
        try {
          return function.sign(input);
        } catch (Exception e) {
          throw new IllegalStateException(e);
        }
      }
    };
  }
}
