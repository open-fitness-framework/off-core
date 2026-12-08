package org.openfitnessframework.off.core.produce;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;
import static org.openfitnessframework.off.core.produce.ProduceFixtures.EVALUATED_AT;
import static org.openfitnessframework.off.core.produce.ProduceFixtures.ISSUER;
import static org.openfitnessframework.off.core.produce.ProduceFixtures.KID;
import static org.openfitnessframework.off.core.produce.ProduceFixtures.POLICY_ID;
import static org.openfitnessframework.off.core.produce.ProduceFixtures.REPORT_ID;
import static org.openfitnessframework.off.core.produce.ProduceFixtures.REPORT_JWS_ID;
import static org.openfitnessframework.off.core.produce.ProduceFixtures.REQUEST_ID;
import static org.openfitnessframework.off.core.produce.ProduceFixtures.X1;
import static org.openfitnessframework.off.core.produce.ProduceFixtures.Y1;
import static org.openfitnessframework.off.core.produce.ProduceFixtures.body;
import static org.openfitnessframework.off.core.produce.ProduceFixtures.codesAndPointers;
import static org.openfitnessframework.off.core.produce.ProduceFixtures.completenessRef;
import static org.openfitnessframework.off.core.produce.ProduceFixtures.conformityRef;
import static org.openfitnessframework.off.core.produce.ProduceFixtures.definitions;
import static org.openfitnessframework.off.core.produce.ProduceFixtures.issued;
import static org.openfitnessframework.off.core.produce.ProduceFixtures.json;
import static org.openfitnessframework.off.core.produce.ProduceFixtures.signer;
import static org.openfitnessframework.off.core.produce.ProduceFixtures.text;
import static org.openfitnessframework.off.core.produce.ProduceFixtures.valid;

import java.nio.charset.StandardCharsets;
import java.security.KeyPairGenerator;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.canon.Digests;
import org.openfitnessframework.off.core.canon.Jcs;
import org.openfitnessframework.off.core.eval.Evaluator;
import org.openfitnessframework.off.core.jose.Signer;
import org.openfitnessframework.off.core.json.JsonObject;
import org.openfitnessframework.off.core.model.AssertionRecord;
import org.openfitnessframework.off.core.model.AssetBinding;
import org.openfitnessframework.off.core.model.DecisionResult;
import org.openfitnessframework.off.core.model.EvaluationStatus;
import org.openfitnessframework.off.core.model.FitnessDecision;
import org.openfitnessframework.off.core.model.FitnessReport;
import org.openfitnessframework.off.core.model.KeyAlgorithm;
import org.openfitnessframework.off.core.model.RequirementResult;
import org.openfitnessframework.off.core.model.Scope;
import org.openfitnessframework.off.core.model.TrustPolicy;
import org.openfitnessframework.off.core.model.TrustedIssuer;
import org.openfitnessframework.off.core.produce.ProduceFixtures.CountingSigner;

/** The pre-flight check and the self-policy (AC-12 – AC-17, EC-2 – EC-5). */
class PreflightTest {

  static ArtifactBytes profile() {
    return RequestAssemblerTest.profile();
  }

  static ArtifactBytes policy() {
    return RequestAssemblerTest.policy();
  }

  static Validation<FitnessDecision> check(List<ArtifactBytes> reports) {
    return check(policy(), reports, EVALUATED_AT);
  }

  static Validation<FitnessDecision> check(
      ArtifactBytes policy, List<ArtifactBytes> reports, Instant evaluatedAt) {
    return Preflight.check(profile(), policy, reports, definitions(), REQUEST_ID, evaluatedAt);
  }

  static ArtifactBytes report(FitnessReport body, String retrievalId) {
    return ArtifactBytes.of(retrievalId, issued(body).jws());
  }

  static ArtifactBytes a2Report() {
    return report(body(), REPORT_JWS_ID);
  }

  static String decisionText(FitnessDecision decision) {
    return text(Jcs.write(decision).value());
  }

  static RequirementResult result(FitnessDecision decision, String id) {
    return decision.requirementResults().stream()
        .filter(r -> r.id().equals(id))
        .findFirst()
        .orElseThrow();
  }

  static FitnessReport withSubject(FitnessReport body, String snapshotId) {
    AssetBinding s = body.subject();
    AssetBinding subject =
        valid(
            AssetBinding.builder()
                .assetId(s.assetId())
                .representationId(s.representationId())
                .snapshotId(snapshotId)
                .digestKind(s.digestKind())
                .digest(s.digest())
                .build());
    return copy(body, subject, body.assertions());
  }

  static FitnessReport copy(
      FitnessReport body, AssetBinding subject, List<AssertionRecord> assertions) {
    return valid(
        FitnessReport.builder()
            .subject(subject)
            .scope(body.scope())
            .coverage(body.coverage())
            .issuedAt(body.issuedAt())
            .assessment(body.assessment())
            .assertions(assertions)
            .evidence(body.evidence())
            .build());
  }

  static ArtifactBytes jws(String header, String payload, String signature) {
    String b64h =
        Base64.getUrlEncoder()
            .withoutPadding()
            .encodeToString(header.getBytes(StandardCharsets.UTF_8));
    String b64p =
        Base64.getUrlEncoder()
            .withoutPadding()
            .encodeToString(payload.getBytes(StandardCharsets.UTF_8));
    return ArtifactBytes.of(
        REPORT_JWS_ID, (b64h + "." + b64p + "." + signature).getBytes(StandardCharsets.US_ASCII));
  }

  @Test
  @DisplayName("§10 / §11 AC-12: the real evaluation with exactly the given policy authorized")
  void runsEvaluation() {
    ArtifactBytes report = a2Report();
    FitnessDecision decision = valid(check(List.of(report)));
    assertThat(decision.evaluationStatus()).isEqualTo(EvaluationStatus.COMPLETED);
    assertThat(decision.result()).isEqualTo(DecisionResult.FIT);
    assertThat(decision.limitations())
        .containsExactly(Evaluator.SUBMITTED_ONLY, Evaluator.NO_REVOCATION);

    AssembledRequest assembled =
        valid(
            RequestAssembler.assemble(
                REQUEST_ID,
                body().subject(),
                Scope.WHOLE,
                EVALUATED_AT,
                profile(),
                policy(),
                List.of(report)));
    assertThat(decision.request().id()).isEqualTo(REQUEST_ID);
    assertThat(decision.request()).isEqualTo(assembled.ref());
  }

  @Test
  @DisplayName("§11 AC-13: decision id from the request JCS, decidedAt, evaluator; byte-identical")
  void identityAndDeterminism() {
    ArtifactBytes report = a2Report();
    FitnessDecision a = valid(check(List.of(report)));
    FitnessDecision b = valid(check(List.of(report)));
    assertThat(a.id()).isEqualTo("urn:off-core:preflight:" + a.request().digest().value());
    assertThat(a.id()).isEqualTo(Preflight.DECISION_ID_PREFIX + a.request().digest().value());
    assertThat(a.decidedAt()).isEqualTo(EVALUATED_AT);
    assertThat(a.evaluator().id()).isEqualTo("urn:off-core:preflight");
    // A release X.Y.Z, a development version X.Y.Z-SNAPSHOT, or a release rehearsal X.Y.Z-rc.N
    // (PROJ-17): the build filters the project version in, whichever it is
    assertThat(a.evaluator().version()).matches("\\d+\\.\\d+\\.\\d+(-SNAPSHOT|-rc\\.\\d+)?");
    assertThat(a.evaluator()).isEqualTo(Preflight.EVALUATOR);
    assertThat(Jcs.write(a).value()).isEqualTo(Jcs.write(b).value());
  }

  @Test
  @DisplayName("§8.2 AC-14: the self-policy: id from the JWK, version self, one issuer and key")
  void selfPolicy() {
    TrustPolicy policy =
        valid(
            Preflight.selfPolicy(
                ISSUER, signer(1), KID, List.of(conformityRef(), completenessRef())));
    String jwk = "{\"crv\":\"P-256\",\"kty\":\"EC\",\"x\":\"" + X1 + "\",\"y\":\"" + Y1 + "\"}";
    assertThat(policy.id())
        .isEqualTo(
            "urn:off-core:self-policy:"
                + Digests.sha256(jwk.getBytes(StandardCharsets.UTF_8)).value());
    assertThat(policy.version()).isEqualTo("self");
    assertThat(policy.trustedIssuers()).hasSize(1);
    TrustedIssuer issuer = policy.trustedIssuers().getFirst();
    assertThat(issuer.issuer()).isEqualTo(ISSUER);
    assertThat(issuer.keys()).hasSize(1);
    assertThat(issuer.keys().getFirst().id()).isEqualTo(KID);
    assertThat(issuer.keys().getFirst().algorithm()).isEqualTo(KeyAlgorithm.ES256);
    assertThat(issuer.keys().getFirst().key().x()).isEqualTo(X1);
    assertThat(issuer.keys().getFirst().key().y()).isEqualTo(Y1);
    assertThat(issuer.allowedDefinitions()).containsExactly(conformityRef(), completenessRef());
    assertThat(policy.allowedMethods()).isNull();
    assertThat(policy.maxAssessmentAgeSeconds()).isNull();
    assertThat(policy.allowedCoverage()).isNull();
    assertThat(policy.requiredExtensions()).isNull();
  }

  @Test
  @DisplayName("§8.2 EC-5 / AC-14: no definitions, invalid issuer or kid, non-P-256 signer")
  void selfPolicyErrors() throws Exception {
    assertThatIllegalArgumentException()
        .isThrownBy(() -> Preflight.selfPolicy(ISSUER, signer(1), KID, List.of()));
    assertThat(
            codesAndPointers(
                Preflight.selfPolicy(
                        "http://validator.example/issuer",
                        signer(1),
                        "key-1",
                        List.of(conformityRef()))
                    .violations()))
        .contains("HTTPS_REQUIRED /trustedIssuers/0/issuer")
        .anyMatch(s -> s.endsWith("/trustedIssuers/0/keys/0/id"));
    KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
    generator.initialize(new ECGenParameterSpec("secp384r1"));
    ECPublicKey p384 = (ECPublicKey) generator.generateKeyPair().getPublic();
    Signer other =
        new Signer() {
          @Override
          public ECPublicKey publicKey() {
            return p384;
          }

          @Override
          public byte[] sign(byte[] signingInput) {
            throw new AssertionError("never called");
          }
        };
    assertThatIllegalStateException()
        .isThrownBy(() -> Preflight.selfPolicy(ISSUER, other, KID, List.of(conformityRef())));
  }

  @Test
  @DisplayName(
      "§11 AC-15 / AC-17: with a self-policy the line follows the standard lines; no signing")
  void withSelfPolicy() {
    CountingSigner signer = new CountingSigner(signer(1));
    TrustPolicy self =
        valid(
            Preflight.selfPolicy(ISSUER, signer, KID, List.of(conformityRef(), completenessRef())));
    ArtifactBytes report = a2Report();
    FitnessDecision decision =
        valid(
            check(
                ArtifactBytes.of(
                    "https://validator.example/self-policy.json", Jcs.write(self).value()),
                List.of(report),
                EVALUATED_AT));
    assertThat(signer.calls).hasValue(0);
    assertThat(decision.result()).isEqualTo(DecisionResult.FIT);
    assertThat(decision.limitations())
        .containsExactly(
            Evaluator.SUBMITTED_ONLY,
            Evaluator.NO_REVOCATION,
            "Pre-flight with a self-generated trust policy; acceptance by a consumer is not established.");
    assertThat(Preflight.SELF_POLICY_LIMITATION).isEqualTo(decision.limitations().getLast());
    assertThat(FitnessDecision.read(Jcs.write(decision).value()).value()).isEqualTo(decision);
  }

  @Test
  @DisplayName("§11 AC-15: the self-policy line is also added after the lines of a richer decision")
  void selfPolicyAfterAllLines() {
    TrustPolicy self =
        valid(
            Preflight.selfPolicy(
                ISSUER, signer(1), KID, List.of(conformityRef(), completenessRef())));
    ArtifactBytes report = a2Report();
    FitnessDecision decision =
        valid(
            check(
                ArtifactBytes.of(
                    "https://validator.example/self-policy.json", Jcs.write(self).value()),
                List.of(
                    report, ArtifactBytes.of("https://validator.example/copy.jwt", report.bytes())),
                EVALUATED_AT));
    assertThat(decision.limitations()).hasSizeGreaterThan(3);
    assertThat(decision.limitations().getLast()).isEqualTo(Preflight.SELF_POLICY_LIMITATION);
    assertThat(decision.limitations().subList(0, 2))
        .containsExactly(Evaluator.SUBMITTED_ONLY, Evaluator.NO_REVOCATION);
  }

  @Test
  @DisplayName("§10.2 AC-16: subject and scope from the first report; others SUBJECT_MISMATCH")
  void subjectFromFirstReport() {
    ArtifactBytes other =
        report(
            withSubject(body(), "https://data.city.example/buildings/snapshots/2026-12-01"),
            "https://validator.example/other.jwt");
    FitnessDecision decision = valid(check(List.of(other, a2Report())));
    // the request is about the first report's snapshot, so the A.2 report is the mismatching one
    assertThat(decisionText(decision)).contains("SUBJECT_MISMATCH");
    for (RequirementResult r : decision.requirementResults()) {
      assertThat(r.excludedTrace())
          .anyMatch(e -> e.report().equals(REPORT_ID) && e.reasons().contains("SUBJECT_MISMATCH"));
    }
  }

  @Test
  @DisplayName("§10 AC-16: first report not decodable or not readable → violations, no decision")
  void firstReportViolations() {
    assertThat(
            codesAndPointers(
                check(
                        List.of(
                            ArtifactBytes.of(
                                REPORT_JWS_ID, "abc".getBytes(StandardCharsets.US_ASCII))))
                    .violations()))
        .containsExactly("MALFORMED_JWS /reports/0");
    assertThat(
            codesAndPointers(
                check(
                        List.of(
                            ArtifactBytes.of(
                                REPORT_JWS_ID, "a.b.c.d".getBytes(StandardCharsets.US_ASCII))))
                    .violations()))
        .containsExactly("MALFORMED_JWS /reports/0");
    assertThat(
            codesAndPointers(
                check(
                        List.of(
                            ArtifactBytes.of(
                                REPORT_JWS_ID, "a..c".getBytes(StandardCharsets.US_ASCII))))
                    .violations()))
        .containsExactly("MALFORMED_JWS /reports/0");
    assertThat(
            codesAndPointers(
                check(
                        List.of(
                            ArtifactBytes.of(
                                REPORT_JWS_ID, "a.b+.c".getBytes(StandardCharsets.US_ASCII))))
                    .violations()))
        .containsExactly("MALFORMED_JWS /reports/0");
    Validation<FitnessDecision> unreadable = check(List.of(jws("{}", "{\"id\": 1}", "c2ln")));
    assertThat(unreadable.isValid()).isFalse();
    assertThat(unreadable.violations()).allMatch(v -> v.pointer().startsWith("/reports/0"));
    assertThat(codesAndPointers(unreadable.violations())).contains("WRONG_JSON_TYPE /reports/0/id");
  }

  @Test
  @DisplayName("§9 AC-16: invalid profile or policy → role-prefixed violations together")
  void invalidProfilePolicy() {
    Validation<FitnessDecision> result =
        Preflight.check(
            ArtifactBytes.of("https://p.example/p.json", "{}".getBytes(StandardCharsets.UTF_8)),
            ArtifactBytes.of(POLICY_ID, "{}".getBytes(StandardCharsets.UTF_8)),
            List.of(ArtifactBytes.of(REPORT_JWS_ID, "x".getBytes(StandardCharsets.UTF_8))),
            definitions(),
            REQUEST_ID,
            EVALUATED_AT);
    List<String> pointers =
        new ArrayList<>(result.violations().stream().map(v -> v.pointer()).toList());
    assertThat(pointers).anyMatch(p -> p.startsWith("/profile"));
    assertThat(pointers).anyMatch(p -> p.startsWith("/trustPolicy"));
    assertThat(pointers).contains("/reports/0");
  }

  @Test
  @DisplayName("§9: an invalid request id is returned as a violation")
  void invalidRequestId() {
    Validation<FitnessDecision> result =
        Preflight.check(
            profile(), policy(), List.of(a2Report()), definitions(), "not a uri", EVALUATED_AT);
    assertThat(codesAndPointers(result.violations())).containsExactly("INVALID_URI /id");
  }

  @Test
  @DisplayName("§4.2: evaluatedAt with fractional seconds is a violation, not a decision")
  void fractionalEvaluatedAt() {
    assertThat(
            codesAndPointers(
                check(policy(), List.of(a2Report()), EVALUATED_AT.plusMillis(1)).violations()))
        .containsExactly("INVALID_TIMESTAMP /evaluatedAt");
  }

  @Test
  @DisplayName("§10.3 EC-2: a changed parameter shows PARAMETERS_MISMATCH")
  void parametersMismatch() {
    AssertionRecord height = body().assertions().get(1);
    AssertionRecord changed =
        valid(
            AssertionRecord.builder()
                .id(height.id())
                .kind(height.kind())
                .definition(height.definition())
                .parameters((JsonObject) json("{\"attribute\": \"width\"}"))
                .executionStatus(height.executionStatus())
                .value(height.value())
                .details(height.details())
                .evidence(height.evidence())
                .limitations(height.limitations())
                .build());
    FitnessReport report =
        copy(body(), body().subject(), List.of(body().assertions().get(0), changed));
    FitnessDecision decision = valid(check(List.of(report(report, REPORT_JWS_ID))));
    assertThat(result(decision, "height-completeness").excludedTrace())
        .anyMatch(e ->
            "heightCompleteness".equals(e.assertion())
                && e.reasons().contains("PARAMETERS_MISMATCH"));
    assertThat(decision.result()).isEqualTo(DecisionResult.NOT_ASSESSABLE);
  }

  @Test
  @DisplayName("§10.2 EC-3: evaluatedAt before validFrom → NOT_YET_VALID at every requirement")
  void notYetValid() {
    FitnessDecision decision =
        valid(check(policy(), List.of(a2Report()), Instant.parse("2026-11-01T00:00:00Z")));
    assertThat(decision.decidedAt()).isEqualTo(Instant.parse("2026-11-01T00:00:00Z"));
    for (RequirementResult r : decision.requirementResults()) {
      assertThat(r.excludedTrace()).anyMatch(e -> e.reasons().contains("NOT_YET_VALID"));
    }
  }

  @Test
  @DisplayName("§10 EC-4: no reports → IllegalArgumentException")
  void noReports() {
    assertThatIllegalArgumentException().isThrownBy(() -> check(List.of()));
  }

  @Test
  @DisplayName("§8.1 AC-17: tampered or unsigned reports fail verification as in a real evaluation")
  void tamperedAndUnsigned() {
    byte[] jws = a2Report().bytes();
    jws[jws.length - 2] = (byte) (jws[jws.length - 2] == 'A' ? 'B' : 'A');
    FitnessDecision tampered = valid(check(List.of(ArtifactBytes.of(REPORT_JWS_ID, jws))));
    assertThat(decisionText(tampered)).contains("INVALID_SIGNATURE");
    assertThat(tampered.result()).isEqualTo(DecisionResult.NOT_ASSESSABLE);

    String payload = text(Jcs.write(issued(body()).credential()).value());
    FitnessDecision unsigned =
        valid(
            check(
                List.of(
                    jws(
                        "{\"alg\":\"none\",\"cty\":\"vc\",\"kid\":\""
                            + KID
                            + "\",\"typ\":\"vc+jwt\"}",
                        payload,
                        ""))));
    assertThat(decisionText(unsigned)).contains("INVALID_SIGNATURE");
    assertThat(unsigned.result()).isEqualTo(DecisionResult.NOT_ASSESSABLE);
  }

  @Test
  @DisplayName("§8.1 AC-17: a report signed with another key under the trusted kid fails")
  void untrustedKey() {
    byte[] jws =
        ReportIssuer.issue(
                body(),
                REPORT_ID,
                ISSUER,
                ProduceFixtures.VALID_FROM,
                null,
                signer(2),
                KID,
                REPORT_JWS_ID)
            .value()
            .jws();
    FitnessDecision decision = valid(check(List.of(ArtifactBytes.of(REPORT_JWS_ID, jws))));
    assertThat(decisionText(decision)).contains("INVALID_SIGNATURE");
    assertThat(decision.result()).isEqualTo(DecisionResult.NOT_ASSESSABLE);
  }

  @Test
  @SuppressWarnings("NullAway")
  @DisplayName("Programming errors: null arguments are rejected")
  void nulls() {
    assertThatNullPointerException()
        .isThrownBy(() ->
            Preflight.check(profile(), policy(), null, definitions(), REQUEST_ID, EVALUATED_AT));
    assertThatNullPointerException()
        .isThrownBy(() ->
            Preflight.check(
                profile(), policy(), List.of(a2Report()), null, REQUEST_ID, EVALUATED_AT));
    assertThatNullPointerException()
        .isThrownBy(() -> Preflight.selfPolicy(null, signer(1), KID, List.of(conformityRef())));
  }
}
