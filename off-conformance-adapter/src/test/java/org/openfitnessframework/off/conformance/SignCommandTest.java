package org.openfitnessframework.off.conformance;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.openfitnessframework.off.core.jose.ReportVerifier;
import org.openfitnessframework.off.core.model.TrustPolicy;
import org.openfitnessframework.off.core.trust.TrustPolicies;

/** {@code sign} (AC-15, AC-16, EC-7). */
class SignCommandTest {

  private static final String SAMPLE = "sign-appendix-a";
  private static final String KEY = "keys/TEST-ONLY-issuer.private.jwk.json";

  @TempDir Path tmp;

  /** The sample sign case with one input replaced by raw JSON, or removed for {@code null}. */
  private Cases.Run sign(byte[] body, byte[] key, String name, @Nullable String json) {
    Cases.Builder builder = new Cases.Builder(tmp.resolve("case"));
    builder.input(
        "reportBody", builder.add("https://validator.example/body.json", "body.json", body));
    builder.string("id", "https://validator.example/reports/2026-0042");
    builder.string("issuer", "https://validator.example/issuer");
    builder.string("validFrom", "2026-11-02T10:00:00Z");
    builder.string("validUntil", "2027-11-02T10:00:00Z");
    builder.string("kid", "https://validator.example/issuer#key-1");
    builder.input("privateKey", builder.add("https://validator.example/key.json", "key.json", key));
    if (json == null) {
      builder.input(name, "null");
    } else {
      builder.input(name, json);
    }
    Path dir = builder.build();
    if (json == null) {
      String text = new String(Cases.bytes(dir.resolve("case.json")), StandardCharsets.UTF_8);
      Cases.write(dir.resolve("case.json"), text.replace(",\"" + name + "\":null", ""));
    }
    return Cases.command("sign", dir, tmp.resolve("report.jwt"));
  }

  private Cases.Run sign(String name, @Nullable String json) {
    return sign(
        Cases.sampleFile(SAMPLE, "report-body.json"), Cases.sampleFile(SAMPLE, KEY), name, json);
  }

  private static void assertUsage(Cases.Run run, String stderr) {
    assertThat(run.exit()).as(run.stderr()).isEqualTo(Adapter.EXIT_USAGE);
    assertThat(run.written()).isFalse();
    assertThat(run.stderr()).contains(stderr);
  }

  @Test
  @DisplayName("AC-15: without validUntil the credential has no end of validity and verifies")
  void withoutValidUntil() {
    Cases.Run run = sign("validUntil", null);
    assertThat(run.exit()).as(run.stderr()).isZero();
    TrustPolicy policy =
        TrustPolicy.read(Cases.sampleFile("verify-valid", "trust-policy.json")).value();
    var verified = ReportVerifier.verify(run.result(), TrustPolicies.keyLookup(policy));
    assertThat(verified.violations()).isEmpty();
    assertThat(verified.value().credential().validUntil()).isNull();
  }

  @Test
  @DisplayName("AC-16: an invalid report body is exit 2 with the violations on stderr")
  void invalidBody() {
    Cases.Run run =
        sign(
            "{\"specVersion\":\"0.3-draft\"}".getBytes(StandardCharsets.UTF_8),
            Cases.sampleFile(SAMPLE, KEY),
            "kid",
            "\"https://validator.example/issuer#key-1\"");
    assertUsage(run, "MISSING_MEMBER");
  }

  @Test
  @DisplayName("AC-16: an id that is not HTTPS is exit 2 (credential violations)")
  void invalidId() {
    assertUsage(sign("id", "\"http://validator.example/r\""), "HTTPS_REQUIRED");
  }

  @Test
  @DisplayName("AC-16: validUntil before validFrom is exit 2 (VALIDITY_ORDER)")
  void validityOrder() {
    assertUsage(sign("validUntil", "\"2025-01-01T00:00:00Z\""), "VALIDITY_ORDER");
  }

  @Test
  @DisplayName("AC-16: a malformed validFrom is exit 2")
  void invalidTimestamp() {
    assertUsage(sign("validFrom", "\"yesterday\""), "INVALID_TIMESTAMP");
  }

  @Test
  @DisplayName("AC-16: a kid that is not an HTTPS URI is exit 2")
  void invalidKid() {
    assertUsage(sign("kid", "\"key-1\""), "cannot be signed");
  }

  @Test
  @DisplayName("AC-8: a missing kid is exit 2")
  void missingKid() {
    assertUsage(sign("kid", null), "/inputs/kid is missing");
  }

  @Test
  @DisplayName("AC-8: an id that is not a string is exit 2")
  void idNotString() {
    assertUsage(sign("id", "1"), "/inputs/id is not a string");
  }

  @Test
  @DisplayName("EC-7: a private key that is not P-256 is exit 2")
  void notP256() {
    String key =
        new String(Cases.sampleFile(SAMPLE, KEY), StandardCharsets.UTF_8)
            .replace("\"P-256\"", "\"P-384\"");
    Cases.Run run =
        sign(
            Cases.sampleFile(SAMPLE, "report-body.json"),
            key.getBytes(StandardCharsets.UTF_8),
            "kid",
            "\"https://validator.example/issuer#key-1\"");
    assertUsage(run, "/inputs/privateKey is not a private P-256 JWK");
  }
}
