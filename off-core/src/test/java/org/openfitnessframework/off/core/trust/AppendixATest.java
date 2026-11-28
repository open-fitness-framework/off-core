package org.openfitnessframework.off.core.trust;

import static org.assertj.core.api.Assertions.assertThat;
import static org.openfitnessframework.off.core.trust.TrustFixtures.*;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.canon.Jcs;
import org.openfitnessframework.off.core.jose.ReportSigner;
import org.openfitnessframework.off.core.jose.ReportVerifier;
import org.openfitnessframework.off.core.jose.SoftwareSigner;
import org.openfitnessframework.off.core.jose.VerifiedReport;
import org.openfitnessframework.off.core.json.JsonObject;
import org.openfitnessframework.off.core.json.JsonValue;
import org.openfitnessframework.off.core.json.OffJson;
import org.openfitnessframework.off.core.model.AssertionRecord;
import org.openfitnessframework.off.core.model.FitnessProfile;
import org.openfitnessframework.off.core.model.FitnessReportCredential;
import org.openfitnessframework.off.core.model.Requirement;
import org.openfitnessframework.off.core.model.TrustPolicy;

/**
 * Appendix A.1, A.2 and A.3 end to end. A.3 pins TEST ONLY key 1 of PROJ-6 instead of its example
 * key (off-specification#17), A.2 is signed with it under the A.3 key id.
 */
class AppendixATest {

  static SoftwareSigner signer() {
    JsonObject keyFile = (JsonObject) OffJson.parse(bytes("/keys/test-key-1.json")).value();
    JsonValue jwk = java.util.Objects.requireNonNull(keyFile.members().get("jwk"));
    return SoftwareSigner.fromJwk(new String(Jcs.write(jwk).value(), StandardCharsets.UTF_8));
  }

  /** A.3 with only x and y replaced by test key 1. */
  static TrustPolicy a3WithTestKey() {
    String text =
        new String(bytes("/spec/a3-trust-policy-on-curve-key.json"), StandardCharsets.UTF_8);
    return TrustPolicy.read(text.replace(X3, X1).replace(Y3, Y1).getBytes(StandardCharsets.UTF_8))
        .value();
  }

  @Test
  @DisplayName(
      "§8.2 / Appendix A AC-22: A.2 verifies with the A.3 lookup, both records authorized and admitted")
  void appendixA() {
    TrustPolicy policy = a3WithTestKey();
    FitnessProfile profile = a1();
    byte[] jws = ReportSigner.sign(a2(), KID, signer());
    Validation<VerifiedReport> verified =
        ReportVerifier.verify(jws, TrustPolicies.keyLookup(policy));
    assertThat(verified.isValid()).isTrue();
    FitnessReportCredential credential = verified.value().credential();

    Map<String, Long> maxAges = new LinkedHashMap<>();
    for (AssertionRecord record : credential.offReport().assertions()) {
      Requirement requirement =
          profile.requirements().stream()
              .filter(r -> r.statement().definition().equals(record.definition()))
              .findFirst()
              .orElseThrow();
      assertThat(TrustPolicies.authorizeDefinition(policy, credential, record).isPassed())
          .as(record.id())
          .isTrue();
      EffectiveConstraints c = TrustPolicies.effectiveConstraints(policy, requirement);
      assertThat(c.isUnsatisfiable()).isFalse();
      assertThat(TrustPolicies.checkAdmission(c, credential, record, EVALUATED).isPassed())
          .as(record.id())
          .isTrue();
      maxAges.put(requirement.id(), c.maxAssessmentAgeSeconds().orElseThrow());
    }
    assertThat(maxAges)
        .containsExactly(
            Map.entry("schema", 63072000L), Map.entry("height-completeness", 31536000L));
  }

  @Test
  @DisplayName(
      "§8.1 / §8.2 AC-22: the original A.3 key id does not verify a report signed under another kid")
  void otherKidRejected() {
    byte[] jws = ReportSigner.sign(a2(), "https://validator.example/issuer/keys/test-1", signer());
    assertThat(ReportVerifier.verify(jws, TrustPolicies.keyLookup(a3WithTestKey())).isValid())
        .isFalse();
    assertThat(List.of(a3().trustedIssuers().get(0).keys().get(0).id())).containsExactly(KID);
  }
}
