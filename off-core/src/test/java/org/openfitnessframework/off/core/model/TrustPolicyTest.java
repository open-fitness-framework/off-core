package org.openfitnessframework.off.core.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.openfitnessframework.off.core.ViolationCode.*;
import static org.openfitnessframework.off.core.model.Fixtures.a3;
import static org.openfitnessframework.off.core.model.Fixtures.a3Original;
import static org.openfitnessframework.off.core.model.Fixtures.assertViolations;
import static org.openfitnessframework.off.core.model.Fixtures.bytes;
import static org.openfitnessframework.off.core.model.Fixtures.get;
import static org.openfitnessframework.off.core.model.Fixtures.v;
import static org.openfitnessframework.off.core.model.Fixtures.with;
import static org.openfitnessframework.off.core.model.Fixtures.without;

import java.math.BigInteger;
import java.util.Base64;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.json.JsonString;
import org.openfitnessframework.off.core.json.JsonValue;

/**
 * Trust policies (§8.2).
 *
 * <p>Deviation from Appendix A.3 (issue #24, <a
 * href="https://github.com/open-fitness-framework/off-specification/issues/17">off-specification#17</a>):
 * the example key of A.3 is not on P-256. The fixture used for AC-40 is A.3 with only {@code x} and
 * {@code y} replaced by a generated public P-256 key; {@link #appendixA3Unchanged()} shows that the
 * unchanged A.3 is rejected with {@code INVALID_KEY}.
 */
class TrustPolicyTest {

  private static final String ISSUER = "/trustedIssuers/0";
  private static final String KEY = ISSUER + "/keys/0";
  private static final String JWK = KEY + "/key";

  /** P-256 generator point (SEC 2), a point on the curve. */
  private static final String GX =
      b64("6b17d1f2e12c4247f8bce6e563a440f277037d812deb33a0f4a13945d898c296");

  private static final String GY =
      b64("4fe342e2fe1a7f9b8ee7eb4a7c0f9e162bce33576b315ececbb6406837bf51f5");

  private static String b64(String hex) {
    byte[] raw = new BigInteger(hex, 16).toByteArray();
    byte[] bytes = new byte[32];
    int n = Math.min(raw.length, 32);
    System.arraycopy(raw, raw.length - n, bytes, 32 - n, n);
    return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
  }

  private static void assertPolicy(JsonValue policy, String... expected) {
    assertViolations(TrustPolicy.read(policy), expected);
  }

  private static String ext(String id) {
    return "[\"" + id + "\"]";
  }

  @Test
  @DisplayName("§8.2 / Appendix A.3 AC-40 AC-3: A.3 (key on the curve) is valid and round-trips")
  void appendixA3() {
    Validation<TrustPolicy> r = TrustPolicy.read(a3());
    assertThat(r.violations()).isEmpty();
    TrustPolicy p = r.value();
    assertThat(p.toJson()).isEqualTo(a3());
    assertThat(p.maxAssessmentAgeSeconds()).isEqualTo(63072000L);
    assertThat(p.allowedCoverage()).isNull();
    assertThat(p.evidenceAccess()).isNull();
    TrustedKey key = p.trustedIssuers().get(0).keys().get(0);
    assertThat(key.algorithm()).isEqualTo(KeyAlgorithm.ES256);
    assertThat(key.key().toJson().members()).containsOnlyKeys("kty", "crv", "x", "y");
    assertThat(TrustPolicy.read(bytes("/spec/a3-trust-policy-on-curve-key.json")).value())
        .isEqualTo(p);
  }

  @Test
  @DisplayName("§8.2 AC-24 (off-specification#17): the unchanged A.3 key is not on P-256")
  void appendixA3Unchanged() {
    assertPolicy(a3Original(), v(INVALID_KEY, JWK));
  }

  @Test
  @DisplayName("§8.2 AC-2: builders and of() give the same objects and violations as reading")
  void builder() {
    TrustPolicy p = TrustPolicy.read(a3()).value();
    Validation<TrustPolicy> built =
        TrustPolicy.builder()
            .id(p.id())
            .version(p.version())
            .trustedIssuers(p.trustedIssuers())
            .allowedMethods(null)
            .maxAssessmentAgeSeconds(p.maxAssessmentAgeSeconds())
            .allowedCoverage(null)
            .evidenceAccess(null)
            .requiredExtensions(null)
            .build();
    assertThat(built.value()).isEqualTo(p);
    TrustedIssuer issuer = p.trustedIssuers().get(0);
    assertThat(
            TrustedIssuer.of(issuer.issuer(), issuer.keys(), issuer.allowedDefinitions()).value())
        .isEqualTo(issuer);
    assertThat(TrustedIssuer.read(issuer.toJson()).value()).isEqualTo(issuer);
    TrustedKey key = issuer.keys().get(0);
    assertThat(TrustedKey.of(key.id(), key.algorithm(), key.key()).value()).isEqualTo(key);
    assertThat(TrustedKey.read(key.toJson()).value()).isEqualTo(key);
    assertThat(PublicKeyJwk.of(GX, GY).value().x()).isEqualTo(GX);
    assertThat(PublicKeyJwk.read(key.key().toJson()).value()).isEqualTo(key.key());
    assertViolations(PublicKeyJwk.of(GY, GX), v(INVALID_KEY, ""));
    assertViolations(PublicKeyJwk.of(null, GY), v(MISSING_MEMBER, ""));
    assertThatThrownBy(() -> new PublicKeyJwk("AA", GY))
        .isInstanceOf(IllegalArgumentException.class);
    assertViolations(
        TrustPolicy.builder().id(p.id()).version(p.version()).trustedIssuers(List.of()).build(),
        v(EMPTY_ARRAY, "/trustedIssuers"));
    assertThat(
            TrustPolicy.builder()
                .id(p.id())
                .version(p.version())
                .trustedIssuers(p.trustedIssuers())
                .allowedMethods(issuer.allowedDefinitions())
                .allowedCoverage(List.of(CoverageKind.COMPLETE))
                .evidenceAccess(EvidenceAccess.SUMMARY)
                .build()
                .value()
                .toJson()
                .members())
        .containsKeys("allowedMethods", "allowedCoverage", "evidenceAccess")
        .doesNotContainKey("requiredExtensions");
  }

  @Test
  @DisplayName("§8.2 AC-5 AC-21: header, id, version and trustedIssuers")
  void policyMembers() {
    assertPolicy(with(a3(), "/type", "\"FitnessDecision\""), v(INVALID_ENUM_VALUE, "/type"));
    assertPolicy(with(a3(), "/id", "\"policies/off\""), v(INVALID_URI, "/id"));
    assertPolicy(with(a3(), "/version", "\"\""), v(INVALID_VALUE, "/version"));
    assertPolicy(with(a3(), "/version", "3"), v(WRONG_JSON_TYPE, "/version"));
    assertPolicy(with(a3(), "/trustedIssuers", "[]"), v(EMPTY_ARRAY, "/trustedIssuers"));
    assertPolicy(without(a3(), "/trustedIssuers"), v(MISSING_MEMBER, ""));
    assertPolicy(with(a3(), "/trustedIssuers/0", "\"x\""), v(WRONG_JSON_TYPE, ISSUER));
  }

  @Test
  @DisplayName("§8.2 AC-22 AC-6: trusted-issuer entries, unique issuers and definitions")
  void issuers() {
    assertPolicy(
        with(a3(), ISSUER + "/issuer", "\"http://validator.example/issuer\""),
        v(HTTPS_REQUIRED, ISSUER + "/issuer"));
    assertPolicy(with(a3(), ISSUER + "/issuer", "\"https://validator.example/issuer#org\""));
    assertPolicy(with(a3(), ISSUER + "/keys", "[]"), v(EMPTY_ARRAY, ISSUER + "/keys"));
    assertPolicy(
        with(a3(), ISSUER + "/allowedDefinitions", "[]"),
        v(EMPTY_ARRAY, ISSUER + "/allowedDefinitions"));
    assertPolicy(
        with(a3(), ISSUER + "/allowedDefinitions/1", get(a3(), ISSUER + "/allowedDefinitions/0")),
        v(DUPLICATE_ENTRY, ISSUER + "/allowedDefinitions/1"));
    assertPolicy(without(a3(), ISSUER + "/keys"), v(MISSING_MEMBER, ISSUER));
    assertPolicy(
        with(a3(), ISSUER + "/allowedIssuers", "[]"),
        v(UNKNOWN_MEMBER, ISSUER + "/allowedIssuers"));
    JsonValue second =
        with(get(a3(), ISSUER), "/keys/0/id", "\"https://validator.example/issuer#key-2\"");
    assertPolicy(
        with(a3(), "/trustedIssuers/1", second), v(DUPLICATE_ENTRY, "/trustedIssuers/1/issuer"));
    JsonValue other = with(second, "/issuer", "\"https://other.example/issuer\"");
    assertPolicy(with(a3(), "/trustedIssuers/1", other));
  }

  @Test
  @DisplayName("§8.2 AC-23 EC-10: key members; key IDs are unique across the policy")
  void keys() {
    assertPolicy(
        with(a3(), KEY + "/id", "\"http://validator.example/issuer#key-1\""),
        v(HTTPS_REQUIRED, KEY + "/id"));
    assertPolicy(
        with(a3(), KEY + "/algorithm", "\"ES384\""), v(INVALID_ENUM_VALUE, KEY + "/algorithm"));
    assertPolicy(
        with(a3(), KEY + "/algorithm", "\"es256\""), v(INVALID_ENUM_VALUE, KEY + "/algorithm"));
    assertPolicy(without(a3(), KEY + "/algorithm"), v(MISSING_MEMBER, KEY));
    assertPolicy(with(a3(), KEY + "/use", "\"sig\""), v(UNKNOWN_MEMBER, KEY + "/use"));
    assertPolicy(
        with(a3(), ISSUER + "/keys/1", get(a3(), KEY)), v(DUPLICATE_ENTRY, ISSUER + "/keys/1/id"));
    JsonValue other = with(get(a3(), ISSUER), "/issuer", "\"https://other.example/issuer\"");
    assertPolicy(
        with(a3(), "/trustedIssuers/1", other), v(DUPLICATE_ENTRY, "/trustedIssuers/1/keys/0/id"));
  }

  @Test
  @DisplayName(
      "§8.2 AC-24 EC-8: x and y are canonical base64url of 32 bytes; the point is on P-256")
  void coordinates() {
    String x = ((JsonString) get(a3(), JWK + "/x")).value();
    String y31 = Base64.getUrlEncoder().withoutPadding().encodeToString(new byte[31]);
    String y33 = Base64.getUrlEncoder().withoutPadding().encodeToString(new byte[33]);
    assertPolicy(with(a3(), JWK + "/y", "\"" + y31 + "\""), v(INVALID_KEY, JWK + "/y"));
    assertPolicy(with(a3(), JWK + "/y", "\"" + y33 + "\""), v(INVALID_KEY, JWK + "/y"));
    assertPolicy(with(a3(), JWK + "/x", "\"" + x + "=\""), v(INVALID_KEY, JWK + "/x"));
    String plus = x.replace('-', '+').replace('_', '/');
    if (!plus.equals(x)) {
      assertPolicy(with(a3(), JWK + "/x", "\"" + plus + "\""), v(INVALID_KEY, JWK + "/x"));
    }
    // non-canonical: the unused low bits of the last character are not zero
    String last = x.substring(0, 42) + (char) (x.charAt(42) == 'A' ? 'B' : x.charAt(42) + 1);
    if (!last.equals(x)) {
      assertPolicy(with(a3(), JWK + "/x", "\"" + last + "\""), v(INVALID_KEY, JWK + "/x"));
    }
    assertPolicy(with(a3(), JWK + "/x", "\" " + x.substring(1) + "\""), v(INVALID_KEY, JWK + "/x"));
    assertPolicy(with(a3(), JWK + "/x", "5"), v(WRONG_JSON_TYPE, JWK + "/x"));
    assertPolicy(without(a3(), JWK + "/y"), v(MISSING_MEMBER, JWK));
    // the generator point is on the curve; swapping coordinates is not
    JsonValue g = with(with(a3(), JWK + "/x", "\"" + GX + "\""), JWK + "/y", "\"" + GY + "\"");
    assertPolicy(g);
    assertPolicy(
        with(with(a3(), JWK + "/x", "\"" + GY + "\""), JWK + "/y", "\"" + GX + "\""),
        v(INVALID_KEY, JWK));
    // a coordinate not below the field prime p
    String p = b64("ffffffff00000001000000000000000000000000ffffffffffffffffffffffff");
    assertPolicy(with(g, JWK + "/x", "\"" + p + "\""), v(INVALID_KEY, JWK));
    assertPolicy(with(g, JWK + "/y", "\"" + p + "\""), v(INVALID_KEY, JWK));
  }

  @Test
  @DisplayName("§8.2 AC-24 EC-9: kty must be EC and crv must be P-256")
  void keyType() {
    assertPolicy(with(a3(), JWK + "/crv", "\"P-384\""), v(INVALID_KEY, JWK + "/crv"));
    assertPolicy(with(a3(), JWK + "/kty", "\"RSA\""), v(INVALID_KEY, JWK + "/kty"));
    assertPolicy(
        with(a3(), JWK, "{\"kty\": \"RSA\", \"n\": \"AQAB\", \"e\": \"AQAB\"}"),
        v(INVALID_KEY, JWK + "/kty"));
    assertPolicy(with(a3(), JWK + "/kty", "1"), v(WRONG_JSON_TYPE, JWK + "/kty"));
    assertPolicy(with(a3(), JWK + "/crv", "null"), v(WRONG_JSON_TYPE, JWK + "/crv"));
    assertPolicy(without(a3(), JWK + "/kty"), v(MISSING_MEMBER, JWK));
    assertPolicy(with(a3(), JWK, "\"key\""), v(WRONG_JSON_TYPE, JWK));
  }

  @Test
  @DisplayName("§8.2 AC-25: a private component d is INVALID_KEY")
  void privateKey() {
    String d = Base64.getUrlEncoder().withoutPadding().encodeToString(new byte[32]);
    assertPolicy(with(a3(), JWK + "/d", "\"" + d + "\""), v(INVALID_KEY, JWK + "/d"));
    assertThat(
            TrustPolicy.read(with(a3(), JWK + "/d", "\"" + d + "\"")).violations().get(0).message())
        .contains("private key must never be part of a trust policy");
    assertPolicy(
        with(with(a3(), JWK + "/d", "1"), JWK + "/kty", "\"OKP\""),
        v(INVALID_KEY, JWK + "/kty"),
        v(INVALID_KEY, JWK + "/d"));
  }

  @ParameterizedTest(name = "§8.2 AC-25: JWK member {0} is UNKNOWN_MEMBER")
  @ValueSource(strings = {"kid", "use", "alg", "key_ops"})
  void extraJwkMembers(String member) {
    assertPolicy(with(a3(), JWK + "/" + member, "\"x\""), v(UNKNOWN_MEMBER, JWK + "/" + member));
  }

  @Test
  @DisplayName("§8.2 §5.3 AC-26: policy-level constraints; allowedIssuers is not allowed")
  void constraints() {
    assertPolicy(
        with(a3(), "/allowedIssuers", "[\"https://validator.example/issuer\"]"),
        v(UNKNOWN_MEMBER, "/allowedIssuers"));
    assertPolicy(with(a3(), "/allowedMethods", "[]"), v(EMPTY_ARRAY, "/allowedMethods"));
    assertPolicy(
        with(a3(), "/maxAssessmentAgeSeconds", "6e7"),
        v(INVALID_DURATION, "/maxAssessmentAgeSeconds"));
    JsonValue empty = with(a3(), "/allowedCoverage", "[]");
    assertPolicy(empty);
    assertThat(TrustPolicy.read(empty).value().toJson()).isEqualTo(empty);
    assertPolicy(
        with(a3(), "/evidenceAccess", "\"none\""), v(INVALID_ENUM_VALUE, "/evidenceAccess"));
    assertPolicy(with(a3(), "/evidenceAccess", "\"summary\""));
    assertPolicy(with(a3(), "/requiredExtensions", "[]"), v(EMPTY_ARRAY, "/requiredExtensions"));
  }

  @Test
  @DisplayName("§2.2 §4.5.1 §5.3.1 §8.3 AC-37 AC-38: E1, E2 and E4 fields in a policy")
  void extensions() {
    assertPolicy(
        with(a3(), "/allowedCoverage", "[\"sampled\"]"),
        v(UNDECLARED_EXTENSION, "/allowedCoverage/0"));
    assertPolicy(
        with(
            with(a3(), "/allowedCoverage", "[\"sampled\"]"),
            "/requiredExtensions",
            ext(Extensions.E1)),
        v(UNSUPPORTED_EXTENSION, "/requiredExtensions/0"));
    assertPolicy(
        with(a3(), "/evidenceAccess", "\"retrievable\""),
        v(UNDECLARED_EXTENSION, "/evidenceAccess"));
    assertPolicy(
        with(
            with(a3(), "/evidenceAccess", "\"retrievable\""),
            "/requiredExtensions",
            ext(Extensions.E2)),
        v(UNSUPPORTED_EXTENSION, "/requiredExtensions/0"));
    JsonValue e4 = with(a3(), "/allowNoCredentialStatus", "\"no\"");
    e4 = with(e4, "/maxStatusAgeSeconds", "-5");
    assertPolicy(
        e4,
        v(UNDECLARED_EXTENSION, "/allowNoCredentialStatus"),
        v(UNDECLARED_EXTENSION, "/maxStatusAgeSeconds"));
    assertPolicy(
        with(e4, "/requiredExtensions", ext(Extensions.E4)),
        v(UNSUPPORTED_EXTENSION, "/requiredExtensions/0"));
    assertPolicy(
        with(a3(), "/requiredExtensions", "[\"" + Extensions.E4 + "\", \"" + Extensions.E4 + "\"]"),
        v(UNSUPPORTED_EXTENSION, "/requiredExtensions/0"),
        v(DUPLICATE_ENTRY, "/requiredExtensions/1"),
        v(UNSUPPORTED_EXTENSION, "/requiredExtensions/1"));
  }
}
