package org.openfitnessframework.off.core.trust;

import static org.assertj.core.api.Assertions.assertThat;
import static org.openfitnessframework.off.core.trust.TrustFixtures.*;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.openfitnessframework.off.core.model.CoverageKind;
import org.openfitnessframework.off.core.model.EvidenceAccess;
import org.openfitnessframework.off.core.model.TrustPolicy;

class EffectiveConstraintsTest {

  static final String THIRD = "https://third.example/issuer";

  static TrustPolicy threeIssuers(String extra) {
    return policy(
        extra,
        issuer(THIRD, THIRD + "#t", X1, Y1, DEF_SCHEMA),
        a2Issuer(),
        issuer(OTHER, OTHER_KID, X1, Y1, DEF_SCHEMA));
  }

  @Test
  @DisplayName("§5.3 / §8.2 AC-6: without profile constraints the policy applies with defaults")
  void policyOnly() {
    EffectiveConstraints c =
        TrustPolicies.effectiveConstraints(threeIssuers(""), requirement(null));
    assertThat(c.issuers()).containsExactly(OTHER, THIRD, ISSUER);
    assertThat(c.anyMethod()).isTrue();
    assertThat(c.methods()).isEmpty();
    assertThat(c.coverage()).containsExactly(CoverageKind.COMPLETE);
    assertThat(c.maxAssessmentAgeSeconds()).isEmpty();
    assertThat(c.evidenceAccess()).isEqualTo(EvidenceAccess.SUMMARY);
    assertThat(c.isUnsatisfiable()).isFalse();
    assertThat(c.unsatisfiableCauses()).isEmpty();
  }

  @Test
  @DisplayName("§5.3 / §8.2 AC-6: allowedIssuers narrows the policy's issuers (intersection)")
  void issuersIntersected() {
    EffectiveConstraints c =
        TrustPolicies.effectiveConstraints(
            threeIssuers(""),
            requirement(
                "{\"allowedIssuers\":[\""
                    + ISSUER
                    + "\",\""
                    + OTHER
                    + "\",\"https://not-in-policy.example/issuer\"]}"));
    assertThat(c.issuers()).containsExactly(OTHER, ISSUER);
    assertThat(c.isUnsatisfiable()).isFalse();
  }

  @Test
  @DisplayName(
      "§5.3 / §8.2 EC-3: allowedIssuers naming no policy issuer is unsatisfiable (issuers)")
  void issuersEmpty() {
    EffectiveConstraints c =
        TrustPolicies.effectiveConstraints(
            policy(""),
            requirement("{\"allowedIssuers\":[\"https://not-in-policy.example/issuer\"]}"));
    assertThat(c.issuers()).isEmpty();
    assertThat(c.isUnsatisfiable()).isTrue();
    assertThat(c.unsatisfiableCauses())
        .extracting(UnsatisfiableCause::member)
        .containsExactly("allowedIssuers");
  }

  @Test
  @DisplayName("§5.3 / §8.2 AC-6: methods intersected when both sides list them")
  void methodsBoth() {
    EffectiveConstraints c =
        TrustPolicies.effectiveConstraints(
            policy("\"allowedMethods\":[" + M2 + "," + M1 + "]"),
            requirement("{\"allowedMethods\":[" + M1 + "," + M1_OTHER_DIGEST + "]}"));
    assertThat(c.methods()).contains(List.of(artifactRef(M1)));
    assertThat(c.anyMethod()).isFalse();
  }

  @Test
  @DisplayName("§5.3 / §8.2 EC-1: policy without allowedMethods, requirement [m1] → [m1]")
  void methodsProfileOnly() {
    EffectiveConstraints c =
        TrustPolicies.effectiveConstraints(
            policy(""), requirement("{\"allowedMethods\":[" + M1 + "]}"));
    assertThat(c.methods()).contains(List.of(artifactRef(M1)));
  }

  @Test
  @DisplayName("§5.3 / §8.2 AC-6: policy allowedMethods apply when the requirement has none")
  void methodsPolicyOnly() {
    EffectiveConstraints c =
        TrustPolicies.effectiveConstraints(
            policy("\"allowedMethods\":[" + M2 + "," + M1 + "]"), requirement("{}"));
    assertThat(c.methods()).contains(List.of(artifactRef(M1), artifactRef(M2)));
  }

  @Test
  @DisplayName("§5.3 / §8.2 EC-2 AC-7: disjoint methods are unsatisfiable (methods), never widened")
  void methodsDisjoint() {
    EffectiveConstraints c =
        TrustPolicies.effectiveConstraints(
            policy("\"allowedMethods\":[" + M1 + "]"),
            requirement("{\"allowedMethods\":[" + M2 + "]}"));
    assertThat(c.methods()).contains(List.of());
    assertThat(c.anyMethod()).isFalse();
    assertThat(c.unsatisfiableCauses())
        .containsExactly(
            new UnsatisfiableCause(
                "allowedMethods", "allowedMethods of profile and policy have no common entry"));
  }

  @Test
  @DisplayName("§5.3 / §8.2 AC-6: coverage defaults to [complete] on both sides and is intersected")
  void coverage() {
    assertThat(
            TrustPolicies.effectiveConstraints(
                    policy("\"allowedCoverage\":[\"complete\"]"),
                    requirement("{\"allowedCoverage\":[\"complete\"]}"))
                .coverage())
        .containsExactly(CoverageKind.COMPLETE);
    assertThat(
            TrustPolicies.effectiveConstraints(
                    policy("\"allowedCoverage\":[\"complete\"]"), requirement(null))
                .coverage())
        .containsExactly(CoverageKind.COMPLETE);
  }

  @Test
  @DisplayName("§5.3 / §8.2 EC-4: requirement allowedCoverage [] is unsatisfiable (coverage)")
  void coverageEmptyRequirement() {
    EffectiveConstraints c =
        TrustPolicies.effectiveConstraints(policy(""), requirement("{\"allowedCoverage\":[]}"));
    assertThat(c.coverage()).isEmpty();
    assertThat(c.unsatisfiableCauses())
        .extracting(UnsatisfiableCause::member)
        .containsExactly("allowedCoverage");
  }

  @Test
  @DisplayName("§8.2 AC-7: policy allowedCoverage [] is unsatisfiable (coverage)")
  void coverageEmptyPolicy() {
    EffectiveConstraints c =
        TrustPolicies.effectiveConstraints(policy("\"allowedCoverage\":[]"), requirement(null));
    assertThat(c.coverage()).isEmpty();
    assertThat(c.isUnsatisfiable()).isTrue();
  }

  @Test
  @DisplayName("§5.3 / §8.2 AC-7: every cause is named, in the order issuers, methods, coverage")
  void everyCause() {
    EffectiveConstraints c =
        TrustPolicies.effectiveConstraints(
            policy("\"allowedMethods\":[" + M1 + "],\"allowedCoverage\":[]"),
            requirement(
                "{\"allowedIssuers\":[\"https://not-in-policy.example/issuer\"],"
                    + "\"allowedMethods\":["
                    + M2
                    + "]}"));
    assertThat(c.unsatisfiableCauses())
        .extracting(UnsatisfiableCause::member)
        .containsExactly("allowedIssuers", "allowedMethods", "allowedCoverage");
    assertThat(c.unsatisfiableCauses())
        .extracting(UnsatisfiableCause::message)
        .allSatisfy(m -> assertThat(m).isNotBlank());
  }

  @Test
  @DisplayName("§5.3 / §8.2 AC-6: maximum age is the smaller one, the present one, or none")
  void maxAge() {
    assertThat(
            TrustPolicies.effectiveConstraints(
                    policy("\"maxAssessmentAgeSeconds\":100"),
                    requirement("{\"maxAssessmentAgeSeconds\":50}"))
                .maxAssessmentAgeSeconds())
        .contains(50L);
    assertThat(
            TrustPolicies.effectiveConstraints(
                    policy("\"maxAssessmentAgeSeconds\":40"),
                    requirement("{\"maxAssessmentAgeSeconds\":50}"))
                .maxAssessmentAgeSeconds())
        .contains(40L);
    assertThat(
            TrustPolicies.effectiveConstraints(
                    policy("\"maxAssessmentAgeSeconds\":40"), requirement(null))
                .maxAssessmentAgeSeconds())
        .contains(40L);
    assertThat(
            TrustPolicies.effectiveConstraints(
                    policy(""), requirement("{\"maxAssessmentAgeSeconds\":0}"))
                .maxAssessmentAgeSeconds())
        .contains(0L);
    assertThat(
            TrustPolicies.effectiveConstraints(policy(""), requirement("{}"))
                .maxAssessmentAgeSeconds())
        .isEmpty();
  }

  @Test
  @DisplayName("§5.3 / §8.2 AC-6: evidenceAccess is summary unless a side says retrievable (E2)")
  void evidenceAccess() {
    // retrievable belongs to E2 and never occurs in a valid core policy or profile (PROJ-15).
    assertThat(
            TrustPolicies.effectiveConstraints(
                    policy("\"evidenceAccess\":\"summary\""),
                    requirement("{\"evidenceAccess\":\"summary\"}"))
                .evidenceAccess())
        .isEqualTo(EvidenceAccess.SUMMARY);
    assertThat(
            TrustPolicies.effectiveConstraints(
                    policy(""), requirement("{\"evidenceAccess\":\"summary\"}"))
                .evidenceAccess())
        .isEqualTo(EvidenceAccess.SUMMARY);
  }

  @Test
  @DisplayName("§5.3 / §8.2 AC-8: the result does not depend on the order of array entries")
  void orderIndependent() {
    TrustPolicy p1 =
        policy(
            "\"allowedMethods\":[" + M1 + "," + M2 + "," + M1_OTHER_DIGEST + "]",
            a2Issuer(),
            issuer(OTHER, OTHER_KID, X1, Y1, DEF_SCHEMA),
            issuer(THIRD, THIRD + "#t", X1, Y1, DEF_SCHEMA));
    TrustPolicy p2 =
        policy(
            "\"allowedMethods\":[" + M1_OTHER_DIGEST + "," + M2 + "," + M1 + "]",
            issuer(THIRD, THIRD + "#t", X1, Y1, DEF_SCHEMA),
            issuer(OTHER, OTHER_KID, X1, Y1, DEF_SCHEMA),
            a2Issuer());
    String r1 =
        "{\"allowedIssuers\":[\""
            + THIRD
            + "\",\""
            + ISSUER
            + "\"],\"allowedMethods\":["
            + M2
            + ","
            + M1_OTHER_DIGEST
            + ","
            + M1
            + "]}";
    String r2 =
        "{\"allowedIssuers\":[\""
            + ISSUER
            + "\",\""
            + THIRD
            + "\"],\"allowedMethods\":["
            + M1
            + ","
            + M2
            + ","
            + M1_OTHER_DIGEST
            + "]}";
    EffectiveConstraints a = TrustPolicies.effectiveConstraints(p1, requirement(r1));
    EffectiveConstraints b = TrustPolicies.effectiveConstraints(p2, requirement(r2));
    assertThat(a).isEqualTo(b).hasSameHashCodeAs(b).hasToString(b.toString());
    assertThat(a.issuers()).containsExactly(THIRD, ISSUER);
    // sorted by id, then digest value
    assertThat(a.methods())
        .contains(List.of(artifactRef(M1), artifactRef(M1_OTHER_DIGEST), artifactRef(M2)));
    assertThat(a.toString()).contains("issuers=[" + THIRD + ", " + ISSUER + "]");
  }

  @Test
  @DisplayName("§5.3 AC-8: equality distinguishes different constraints")
  void equality() {
    EffectiveConstraints a = TrustPolicies.effectiveConstraints(policy(""), requirement(null));
    assertThat(a)
        .isEqualTo(TrustPolicies.effectiveConstraints(policy(""), requirement(null)))
        .isNotEqualTo("x");
    assertThat(a)
        .isNotEqualTo(
            TrustPolicies.effectiveConstraints(
                policy("\"maxAssessmentAgeSeconds\":1"), requirement(null)));
    assertThat(a)
        .isNotEqualTo(
            TrustPolicies.effectiveConstraints(
                policy("\"allowedMethods\":[" + M1 + "]"), requirement(null)));
    assertThat(a)
        .isNotEqualTo(TrustPolicies.effectiveConstraints(threeIssuers(""), requirement(null)));
    assertThat(a)
        .isNotEqualTo(
            TrustPolicies.effectiveConstraints(
                policy(""), requirement("{\"allowedCoverage\":[]}")));
    assertThat(a.toString()).contains("methods=any");
  }
}
