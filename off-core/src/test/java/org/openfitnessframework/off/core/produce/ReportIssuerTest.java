package org.openfitnessframework.off.core.produce;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.openfitnessframework.off.core.produce.ProduceFixtures.ISSUER;
import static org.openfitnessframework.off.core.produce.ProduceFixtures.KID;
import static org.openfitnessframework.off.core.produce.ProduceFixtures.REPORT_ID;
import static org.openfitnessframework.off.core.produce.ProduceFixtures.REPORT_JWS_ID;
import static org.openfitnessframework.off.core.produce.ProduceFixtures.VALID_FROM;
import static org.openfitnessframework.off.core.produce.ProduceFixtures.VALID_UNTIL;
import static org.openfitnessframework.off.core.produce.ProduceFixtures.a2;
import static org.openfitnessframework.off.core.produce.ProduceFixtures.body;
import static org.openfitnessframework.off.core.produce.ProduceFixtures.issued;
import static org.openfitnessframework.off.core.produce.ProduceFixtures.signer;
import static org.openfitnessframework.off.core.produce.ProduceFixtures.text;

import java.nio.charset.StandardCharsets;
import java.security.interfaces.ECPublicKey;
import java.util.Base64;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.canon.Digests;
import org.openfitnessframework.off.core.canon.Jcs;
import org.openfitnessframework.off.core.jose.InMemoryKeyLookup;
import org.openfitnessframework.off.core.jose.P256PublicKey;
import org.openfitnessframework.off.core.jose.ReportVerifier;
import org.openfitnessframework.off.core.jose.Signer;
import org.openfitnessframework.off.core.jose.VerifiedReport;
import org.openfitnessframework.off.core.produce.ProduceFixtures.CountingSigner;

/** Issuing a signed report in one call (AC-6 – AC-8). */
class ReportIssuerTest {

  @Test
  @DisplayName("§6.1 / §8.1 AC-6: JWS bytes with JCS header and payload, and the ArtifactRef")
  void issues() {
    IssuedReport report = issued(body());
    String[] parts = new String(report.jws(), StandardCharsets.US_ASCII).split("\\.");
    assertThat(parts).hasSize(3);
    assertThat(text(Base64.getUrlDecoder().decode(parts[0])))
        .isEqualTo("{\"alg\":\"ES256\",\"cty\":\"vc\",\"kid\":\"" + KID + "\",\"typ\":\"vc+jwt\"}");
    assertThat(Base64.getUrlDecoder().decode(parts[1])).isEqualTo(Jcs.write(a2()).value());
    assertThat(report.credential()).isEqualTo(a2());
    assertThat(report.ref().id()).isEqualTo(REPORT_JWS_ID);
    assertThat(report.ref().digest()).isEqualTo(Digests.sha256(report.jws()));
    assertThat(report.artifact()).isEqualTo(ArtifactBytes.of(REPORT_JWS_ID, report.jws()));
  }

  @Test
  @DisplayName("§8.1 AC-7: PROJ-6 verification succeeds and the ArtifactRef verifies the bytes")
  void verifies() {
    IssuedReport report = issued(body());
    Validation<VerifiedReport> verified =
        ReportVerifier.verify(
            report.jws(),
            InMemoryKeyLookup.of(ISSUER, KID, P256PublicKey.of(signer(1).publicKey())));
    assertThat(verified.isValid()).isTrue();
    assertThat(verified.value().credential()).isEqualTo(report.credential());
    assertThat(Digests.verify(report.ref(), report.jws()).isValid()).isTrue();
  }

  @Test
  @DisplayName("§8.1 AC-6: without validUntil; same inputs give the same JWS bytes")
  void withoutValidUntilAndDeterministic() {
    IssuedReport a =
        ReportIssuer.issue(
                body(), REPORT_ID, ISSUER, VALID_FROM, null, signer(1), KID, REPORT_JWS_ID)
            .value();
    assertThat(a.credential().validUntil()).isNull();
    // ECDSA signatures are randomized; the signing input is identical
    IssuedReport b =
        ReportIssuer.issue(
                body(), REPORT_ID, ISSUER, VALID_FROM, null, signer(1), KID, REPORT_JWS_ID)
            .value();
    String inputA = new String(a.jws(), StandardCharsets.US_ASCII);
    String inputB = new String(b.jws(), StandardCharsets.US_ASCII);
    assertThat(inputA.substring(0, inputA.lastIndexOf('.')))
        .isEqualTo(inputB.substring(0, inputB.lastIndexOf('.')));
  }

  @Test
  @DisplayName("§6.1 AC-6: credential violations are returned and the signer is not called")
  void credentialViolations() {
    CountingSigner signer = new CountingSigner(signer(1));
    Validation<IssuedReport> result =
        ReportIssuer.issue(
            body(),
            "http://validator.example/r",
            ISSUER,
            VALID_UNTIL,
            VALID_FROM,
            signer,
            KID,
            REPORT_JWS_ID);
    assertThat(result.isValid()).isFalse();
    assertThat(result.violations())
        .extracting(v -> v.code().name())
        .contains("HTTPS_REQUIRED", "VALIDITY_ORDER");
    assertThat(signer.calls).hasValue(0);
  }

  @Test
  @DisplayName("§8.1 AC-8: a signer failing the PROJ-6 self-check propagates IllegalStateException")
  void signerSelfCheck() {
    Signer wrong =
        new Signer() {
          @Override
          public ECPublicKey publicKey() {
            return signer(1).publicKey();
          }

          @Override
          public byte[] sign(byte[] signingInput) {
            return signer(2).sign(signingInput);
          }
        };
    assertThatIllegalStateException()
        .isThrownBy(() ->
            ReportIssuer.issue(
                body(), REPORT_ID, ISSUER, VALID_FROM, VALID_UNTIL, wrong, KID, REPORT_JWS_ID));
  }

  @Test
  @DisplayName("Caller errors: retrieval id not absolute, kid not HTTPS; the signer is not called")
  void callerErrors() {
    CountingSigner signer = new CountingSigner(signer(1));
    assertThatIllegalArgumentException()
        .isThrownBy(() ->
            ReportIssuer.issue(
                body(), REPORT_ID, ISSUER, VALID_FROM, VALID_UNTIL, signer, KID, "relative/x"));
    assertThatIllegalArgumentException()
        .isThrownBy(() ->
            ReportIssuer.issue(
                body(),
                REPORT_ID,
                ISSUER,
                VALID_FROM,
                VALID_UNTIL,
                signer,
                "key-1",
                REPORT_JWS_ID));
    assertThat(signer.calls).hasValue(0);
  }

  @Test
  @DisplayName("IssuedReport: equality, copies and toString")
  void value() {
    IssuedReport a = issued(body());
    byte[] jws = a.jws();
    jws[0] = 'x';
    assertThat(a.jws()[0]).isNotEqualTo((byte) 'x');
    IssuedReport same = new IssuedReport(a.credential(), a.jws(), a.ref());
    assertThat(same).isEqualTo(a).hasSameHashCodeAs(a);
    assertThat(a).isNotEqualTo(issued(body())).isNotEqualTo("x");
    assertThat(a.toString()).contains(REPORT_JWS_ID);
  }
}
