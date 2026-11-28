package org.openfitnessframework.off.core.jose;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;
import java.util.Objects;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.ViolationCode;
import org.openfitnessframework.off.core.jose.internal.P256;
import org.openfitnessframework.off.core.json.JsonObject;
import org.openfitnessframework.off.core.json.OffJson;
import org.openfitnessframework.off.core.model.FitnessReportCredential;

/** Shared fixtures of the JOSE tests: the two TEST ONLY keys and Appendix A.2. */
final class JoseFixtures {

  static final String KID = "https://validator.example/issuer/keys/test-1";
  static final String KID_2 = "https://validator.example/issuer/keys/test-2";
  static final String ISSUER = "https://validator.example/issuer";

  private JoseFixtures() {}

  static byte[] bytes(String resource) {
    try (InputStream in =
        Objects.requireNonNull(JoseFixtures.class.getResourceAsStream(resource), resource)) {
      return in.readAllBytes();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  static JsonObject keyFile(int n) {
    return (JsonObject) OffJson.parse(bytes("/keys/test-key-" + n + ".json")).value();
  }

  /** The private JWK of test key n as JSON text. */
  static String jwk(int n) {
    return new String(
        org.openfitnessframework.off.core.canon.Jcs.write(
                Objects.requireNonNull(keyFile(n).members().get("jwk")))
            .value(),
        StandardCharsets.UTF_8);
  }

  static SoftwareSigner signer(int n) {
    return SoftwareSigner.fromJwk(jwk(n));
  }

  static SoftwareSigner signer() {
    return signer(1);
  }

  static byte[] a2Bytes() {
    return bytes("/spec/a2-report-credential.json");
  }

  static FitnessReportCredential a2() {
    return FitnessReportCredential.read(a2Bytes()).value();
  }

  static InMemoryKeyLookup lookup() {
    return InMemoryKeyLookup.of(ISSUER, KID, signer().p256PublicKey());
  }

  static byte[] signedA2() {
    return ReportSigner.sign(a2(), KID, signer());
  }

  static String ascii(byte[] bytes) {
    return new String(bytes, StandardCharsets.US_ASCII);
  }

  static byte[] ascii(String text) {
    return text.getBytes(StandardCharsets.US_ASCII);
  }

  static String b64(byte[] bytes) {
    return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
  }

  static String b64(String utf8) {
    return b64(utf8.getBytes(StandardCharsets.UTF_8));
  }

  static byte[] unb64(String text) {
    return Base64.getUrlDecoder().decode(text);
  }

  static String[] parts(byte[] jws) {
    return ascii(jws).split("\\.", -1);
  }

  /** Builds a JWS from a raw header and payload, signed correctly with test key 1. */
  static byte[] jws(String header, byte[] payload) {
    return jws(b64(header), b64(payload), signer());
  }

  static byte[] jws(String headerB64, String payloadB64, SoftwareSigner signer) {
    String input = headerB64 + "." + payloadB64;
    return ascii(input + "." + b64(signer.sign(ascii(input))));
  }

  static String offHeader(String kid) {
    return "{\"alg\":\"ES256\",\"cty\":\"vc\",\"kid\":\"" + kid + "\",\"typ\":\"vc+jwt\"}";
  }

  static byte[] withSignature(byte[] jws, byte[] signature) {
    String[] p = parts(jws);
    return ascii(p[0] + "." + p[1] + "." + b64(signature));
  }

  static byte[] highS(byte[] signature) {
    BigInteger s = new BigInteger(1, Arrays.copyOfRange(signature, 32, 64));
    byte[] out = signature.clone();
    System.arraycopy(P256.fixed(P256.N.subtract(s)), 0, out, 32, 32);
    return out;
  }

  static void assertOnly(Validation<?> result, ViolationCode code) {
    assertThat(result.isValid()).as("valid").isFalse();
    assertThat(result.violations()).as(result.violations().toString()).hasSize(1);
    assertThat(result.violations().getFirst().code()).isEqualTo(code);
    assertThat(result.violations().getFirst().pointer()).isEmpty();
  }
}
