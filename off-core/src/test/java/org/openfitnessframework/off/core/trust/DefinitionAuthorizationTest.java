package org.openfitnessframework.off.core.trust;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.openfitnessframework.off.core.trust.TrustFixtures.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.openfitnessframework.off.core.model.AssertionRecord;
import org.openfitnessframework.off.core.model.FitnessReportCredential;
import org.openfitnessframework.off.core.model.TrustPolicy;

class DefinitionAuthorizationTest {

  @Test
  @DisplayName("§8.2 AC-4: a definition in the issuer's allowedDefinitions is authorized")
  void authorized() {
    FitnessReportCredential a2 = a2();
    TrustPolicy policy = policy("");
    assertThat(TrustPolicies.authorizeDefinition(policy, a2, record(a2, 0)).isPassed()).isTrue();
    assertThat(TrustPolicies.authorizeDefinition(policy, a2, record(a2, 1)))
        .isEqualTo(TrustCheck.passed());
  }

  @Test
  @DisplayName("§8.2 AC-4: a definition missing from allowedDefinitions is UNAUTHORIZED_DEFINITION")
  void missing() {
    FitnessReportCredential a2 = a2();
    TrustPolicy policy = policy("", issuer(ISSUER, KID, X3, Y3, DEF_SCHEMA));
    assertThat(TrustPolicies.authorizeDefinition(policy, a2, record(a2, 0)).isPassed()).isTrue();
    TrustCheck check = TrustPolicies.authorizeDefinition(policy, a2, record(a2, 1));
    assertThat(check.codes()).containsExactly(TrustReasonCode.UNAUTHORIZED_DEFINITION);
    assertThat(check.reasons().get(0).message())
        .contains("attribute-completeness/1.0")
        .contains("heightCompleteness")
        .contains(ISSUER);
  }

  @Test
  @DisplayName("§8.2 AC-4: the digest must match too (same id, other digest)")
  void otherDigest() {
    FitnessReportCredential a2 = a2();
    TrustPolicy policy =
        policy(
            "",
            issuer(
                ISSUER,
                KID,
                X3,
                Y3,
                DEF_SCHEMA,
                ref("https://defs.example.org/off/attribute-completeness/1.0", 'c')));
    assertThat(TrustPolicies.authorizeDefinition(policy, a2, record(a2, 1)).codes())
        .containsExactly(TrustReasonCode.UNAUTHORIZED_DEFINITION);
  }

  @Test
  @DisplayName(
      "§8.2 AC-5: a definition authorized only for another issuer is UNAUTHORIZED_DEFINITION")
  void otherIssuerOnly() {
    FitnessReportCredential a2 = a2();
    TrustPolicy policy =
        policy(
            "",
            issuer(ISSUER, KID, X3, Y3, DEF_SCHEMA),
            issuer(OTHER, OTHER_KID, X1, Y1, DEF_SCHEMA, DEF_HEIGHT));
    assertThat(TrustPolicies.authorizeDefinition(policy, a2, record(a2, 1)).codes())
        .containsExactly(TrustReasonCode.UNAUTHORIZED_DEFINITION);
  }

  @Test
  @DisplayName("§8.2 AC-4: an issuer without a trusted-issuer entry is never authorized")
  void untrustedIssuer() {
    FitnessReportCredential other = withIssuer("https://unknown.example/issuer");
    TrustCheck check = TrustPolicies.authorizeDefinition(policy(""), other, record(other, 0));
    assertThat(check.codes()).containsExactly(TrustReasonCode.UNAUTHORIZED_DEFINITION);
    assertThat(check.reasons().get(0).message()).contains("not a trusted issuer");
  }

  @Test
  @DisplayName("§8.2: a record that is not one of the report's records is a programming error")
  void foreignRecord() {
    FitnessReportCredential a2 = a2();
    AssertionRecord foreign = foreign(record(a2, 0));
    assertThatThrownBy(() -> TrustPolicies.authorizeDefinition(policy(""), a2, foreign))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("is not a record of report");
  }

  static AssertionRecord foreign(AssertionRecord original) {
    return new AssertionRecord(
        "other",
        original.kind(),
        original.definition(),
        original.parameters(),
        original.assertedBy(),
        original.result(),
        original.executionStatus(),
        original.value(),
        original.details(),
        original.evidence(),
        original.limitations());
  }
}
