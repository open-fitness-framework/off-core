package org.openfitnessframework.off.core.examples;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.DynamicTest.dynamicTest;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.Signature;
import java.util.Base64;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.DynamicContainer;
import org.junit.jupiter.api.DynamicNode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.Violation;
import org.openfitnessframework.off.core.ViolationCode;
import org.openfitnessframework.off.core.canon.Jcs;
import org.openfitnessframework.off.core.jose.InMemoryKeyLookup;
import org.openfitnessframework.off.core.jose.KeyLookup;
import org.openfitnessframework.off.core.jose.P256PublicKey;
import org.openfitnessframework.off.core.jose.ReportVerifier;
import org.openfitnessframework.off.core.jose.VerifiedReport;
import org.openfitnessframework.off.core.json.JsonObject;
import org.openfitnessframework.off.core.json.JsonValue;
import org.openfitnessframework.off.core.model.TrustPolicy;
import org.openfitnessframework.off.core.model.TrustedIssuer;
import org.openfitnessframework.off.core.model.TrustedKey;
import org.openfitnessframework.off.core.trust.TrustPolicies;

/** Every generated report JWS verified with PROJ-6 and the policy's key lookup (AC-9, EC-5). */
class ExampleReportsTest {

  @TestFactory
  @DisplayName("AC-9: every generated JWS verifies with the trust policy's keys")
  Stream<DynamicNode> reports() {
    return SpecExamples.all().stream()
        .map(example ->
            DynamicContainer.dynamicContainer(
                SpecExamples.label(example.name()),
                example.reports().stream()
                    .map(report -> dynamicTest(report.output(), () -> verify(example, report)))));
  }

  @Test
  @DisplayName(
      "EC-5: clinical trial RA2 carries corrects; its signature verifies and it is rejected with"
          + " UNSUPPORTED_EXTENSION only")
  void correctingReport() {
    SpecExample example = SpecExamples.get("clinical-trial-submission");
    SpecExample.Report ra2 =
        example.reports().stream()
            .filter(r -> r.output().equals("reports/conformiq-2026-11-1288.jwt"))
            .findFirst()
            .orElseThrow();
    JsonObject report =
        SpecExample.object(
            SpecExample.member(
                SpecExample.object(
                    SpecExample.member(
                        SpecExample.object(example.tree(ra2.credentialOutput())),
                        "credentialSubject")),
                "offReport"));
    assertThat(report.get("corrects")).isPresent();
    verify(example, ra2);
  }

  private static void verify(SpecExample example, SpecExample.Report report) {
    byte[] jws = example.jws(report);
    JsonValue credential = example.tree(report.credentialOutput());
    String where = "example " + example.name() + ": " + report.output();
    if (example.usesExtensions()) {
      KeyLookup lookup = pinnedKeys(example);
      String issuer =
          SpecExample.string(SpecExample.member(SpecExample.object(credential), "issuer"));
      P256PublicKey key =
          lookup
              .find(issuer, report.kid(), "ES256")
              .orElseThrow(() -> new AssertionError(where + ": the policy pins no key"));
      assertThat(signatureVerifies(jws, key)).as(where + ": signature").isTrue();
      Validation<VerifiedReport> verified = ReportVerifier.verify(jws, lookup);
      assertThat(verified.isValid()).as(where + " must be rejected").isFalse();
      assertThat(verified.violations())
          .as(where)
          .isNotEmpty()
          .extracting(Violation::code)
          .containsOnly(ViolationCode.UNSUPPORTED_EXTENSION);
      return;
    }
    TrustPolicy policy = TrustPolicy.read(example.bytes(example.trustPolicy().path())).value();
    Validation<VerifiedReport> verified =
        ReportVerifier.verify(jws, TrustPolicies.keyLookup(policy));
    assertThat(verified.violations()).as(where).isEmpty();
    byte[] committed = Jcs.write(credential).value();
    assertThat(verified.value().payloadBytes()).as(where).isEqualTo(committed);
    assertThat(Jcs.write(verified.value().credential()).value()).as(where).isEqualTo(committed);
    assertThat(verified.value().kid()).isEqualTo(report.kid());
  }

  /**
   * The keys the example's policy pins, read from its {@code trustedIssuers} with the public API
   * because the clinical trial policy itself is rejected (E1/E2/E4).
   */
  private static KeyLookup pinnedKeys(SpecExample example) {
    JsonObject policy = SpecExample.object(example.tree(example.trustPolicy().path()));
    InMemoryKeyLookup.Builder builder = InMemoryKeyLookup.builder();
    for (JsonValue element : SpecExample.array(SpecExample.member(policy, "trustedIssuers"))) {
      Validation<TrustedIssuer> trusted = TrustedIssuer.read(element);
      assertThat(trusted.violations()).as(example.name() + ": trusted issuer").isEmpty();
      for (TrustedKey key : trusted.value().keys()) {
        builder.add(trusted.value().issuer(), key.id(), key.key());
      }
    }
    return builder.build();
  }

  /** ES256 with the JDK, independent of {@link ReportVerifier}. */
  private static boolean signatureVerifies(byte[] jws, P256PublicKey key) {
    String text = new String(jws, StandardCharsets.US_ASCII);
    int dot = text.lastIndexOf('.');
    try {
      Signature verifier = Signature.getInstance("SHA256withECDSAinP1363Format");
      verifier.initVerify(key.toEcPublicKey());
      verifier.update(text.substring(0, dot).getBytes(StandardCharsets.US_ASCII));
      return verifier.verify(Base64.getUrlDecoder().decode(text.substring(dot + 1)));
    } catch (GeneralSecurityException e) {
      throw new AssertionError(e);
    }
  }
}
