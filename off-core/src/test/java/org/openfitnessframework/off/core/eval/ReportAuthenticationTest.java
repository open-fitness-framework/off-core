package org.openfitnessframework.off.core.eval;

import static org.assertj.core.api.Assertions.assertThat;
import static org.openfitnessframework.off.core.eval.EvalFixtures.*;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.openfitnessframework.off.core.Violation;
import org.openfitnessframework.off.core.ViolationCode;
import org.openfitnessframework.off.core.json.JsonLimits;
import org.openfitnessframework.off.core.model.ArtifactRef;
import org.openfitnessframework.off.core.model.Extensions;
import org.openfitnessframework.off.core.resolve.ArtifactResolver;

/** Step 2: resolve and authenticate reports (§10.2, §8.1, §8.2; AC-12 – AC-15). */
class ReportAuthenticationTest {

  static final String JWT = "https://validator.example/reports/r.jwt";

  private static InventoryEntry.Excluded excluded(InventoryEntry entry) {
    assertThat(entry).isInstanceOf(InventoryEntry.Excluded.class);
    return (InventoryEntry.Excluded) entry;
  }

  /** Asserts exactly one step 2 reason and no authenticated report (AC-15). */
  private static void assertStep2(InventoryEntry entry, String code) {
    InventoryEntry.Excluded e = excluded(entry);
    assertThat(reasons(e)).containsExactly(code);
    assertThat(e.authenticated()).isEmpty();
  }

  @Test
  @DisplayName("§10.2 AC-12: a report that is not found → excluded REPORT_UNAVAILABLE")
  void notFound() {
    Case c = new Case().reference(pin(JWT, sign(a2())));
    InventoryEntry entry = c.only();
    assertStep2(entry, "REPORT_UNAVAILABLE");
    assertThat(excluded(entry).reasons().getFirst().message()).contains(JWT);
  }

  @Test
  @DisplayName("§10.2 / §4.3 AC-12: a report with other bytes → excluded DIGEST_MISMATCH")
  void digestMismatch() {
    Case c = new Case();
    ArtifactRef ref = pin(JWT, sign(a2()));
    c.reference(ref);
    ArtifactResolver delegate = c.resolver();
    byte[] other = sign(a2With("/validFrom", "\"2026-11-02T10:00:01Z\""));
    ArtifactResolver resolver =
        r ->
            r.id().equals(JWT)
                ? ArtifactResolver.Lookup.found(new ByteArrayInputStream(other))
                : delegate.lookup(r);
    PreparationResult result =
        EvaluationPreparation.prepare(
            c.requestBytes(), resolver, Set.of(c.policyRef()), c.definitions, c.limits);
    assertStep2(((PreparedEvaluation) result).inventory().getFirst(), "DIGEST_MISMATCH");
  }

  @Test
  @DisplayName("§10.2 / §4.1 AC-12: a report over the artifact limit → excluded RESOURCE_LIMIT")
  void artifactLimit() {
    Case c = new Case();
    byte[] jws = sign(a2());
    c.report(JWT, jws);
    int limit = Math.max(c.profileBytes.length, c.policyBytes.length);
    assertThat(jws.length).isGreaterThan(limit);
    c.limits = EvaluationLimits.DEFAULTS.withMaxArtifactBytes(limit);
    assertStep2(c.only(), "RESOURCE_LIMIT");
  }

  @Test
  @DisplayName("§8.1 AC-13: a JWS over the document limit → excluded RESOURCE_LIMIT")
  void documentLimit() {
    Case c = new Case();
    byte[] jws = sign(a2());
    c.report(JWT, jws);
    int limit =
        Math.max(c.requestBytes().length, Math.max(c.profileBytes.length, c.policyBytes.length));
    assertThat(jws.length).isGreaterThan(limit);
    c.limits =
        EvaluationLimits.DEFAULTS.withDocumentLimits(
            JsonLimits.DEFAULTS.withMaxDocumentBytes(limit));
    assertStep2(c.only(), "RESOURCE_LIMIT");
  }

  @Test
  @DisplayName("§8.1 AC-13: a tampered signature → excluded INVALID_SIGNATURE")
  void invalidSignature() {
    byte[] jws = sign(a2());
    jws[jws.length - 2] = (byte) (jws[jws.length - 2] == 'A' ? 'B' : 'A');
    assertStep2(caseWith(jws).only(), "INVALID_SIGNATURE");
  }

  private static Case caseWith(byte[] jws) {
    Case c = new Case();
    c.report(JWT, jws);
    return c;
  }

  @Test
  @DisplayName("§8.1 AC-13: not a JWS → excluded INVALID_SIGNATURE")
  void malformed() {
    assertStep2(
        caseWith("not a jws".getBytes(StandardCharsets.US_ASCII)).only(), "INVALID_SIGNATURE");
  }

  @Test
  @DisplayName("§8.1 AC-13: signed with another key under the pinned kid → INVALID_SIGNATURE")
  void otherKey() {
    assertStep2(caseWith(sign(jcs(a2()), KID, 2)).only(), "INVALID_SIGNATURE");
  }

  @Test
  @DisplayName("§8.1 / §8.2 AC-13: a kid the policy does not pin → excluded UNTRUSTED_ISSUER")
  void unknownKid() {
    assertStep2(
        caseWith(sign(jcs(a2()), "https://validator.example/issuer#key-9", 1)).only(),
        "UNTRUSTED_ISSUER");
  }

  @Test
  @DisplayName(
      "§8.2 AC-13 / EC-4: a report of an issuer not in the policy → excluded UNTRUSTED_ISSUER")
  void untrustedIssuer() {
    assertStep2(
        caseWith(sign(a2With("/issuer", "\"" + OTHER_ISSUER + "\""))).only(), "UNTRUSTED_ISSUER");
  }

  @Test
  @DisplayName("§6.1 / §6.3 AC-13: a structurally invalid payload → excluded INVALID_VALUE")
  void structurallyInvalid() {
    InventoryEntry entry = caseWith(sign(a2With("/type", "[\"VerifiableCredential\"]"))).only();
    assertStep2(entry, "INVALID_VALUE");
    assertThat(excluded(entry).reasons().getFirst().message())
        .contains("INVALID_CREDENTIAL_TYPE")
        .contains("\"/type\"");
  }

  @Test
  @DisplayName("§6.1 / §6.3 AC-13: validUntil not after validFrom → excluded INVALID_TIME")
  void validityOrder() {
    assertStep2(
        caseWith(sign(a2With("/validUntil", "\"2026-11-02T10:00:00Z\""))).only(), "INVALID_TIME");
  }

  @Test
  @DisplayName("§4.2 AC-13: a malformed timestamp → excluded INVALID_TIME")
  void malformedTimestamp() {
    assertStep2(
        caseWith(sign(a2With("/validFrom", "\"2026-11-02T10:00:00.5Z\""))).only(), "INVALID_TIME");
  }

  @Test
  @DisplayName("§8.1 AC-13: a payload that is not JSON → excluded INVALID_VALUE")
  void payloadNotJson() {
    assertStep2(
        caseWith(sign("not json".getBytes(StandardCharsets.UTF_8), KID, 1)).only(),
        "INVALID_VALUE");
  }

  @Test
  @DisplayName("§8.1 AC-13 / AC-15: invalid signature and invalid payload → only INVALID_SIGNATURE")
  void signatureBeforeStructure() {
    byte[] jws = sign(a2With("/type", "[\"VerifiableCredential\"]"));
    jws[jws.length - 2] = (byte) (jws[jws.length - 2] == 'A' ? 'B' : 'A');
    assertStep2(caseWith(jws).only(), "INVALID_SIGNATURE");
  }

  @Test
  @DisplayName(
      "§2.2 / §10.2 AC-14: an authenticated report declaring extensions → UNSUPPORTED_EXTENSION")
  void declaredExtension() {
    assertStep2(
        caseWith(
                sign(
                    a2With(
                        "/credentialSubject/offReport/requiredExtensions",
                        "[\"" + Extensions.E3 + "\"]")))
            .only(),
        "UNSUPPORTED_EXTENSION");
  }

  @Test
  @DisplayName("§10.2 / §8.3 AC-14: credentialStatus with E4 declared → UNSUPPORTED_EXTENSION")
  void statusWithE4() {
    var payload =
        with(
            a2With(
                "/credentialSubject/offReport/requiredExtensions", "[\"" + Extensions.E4 + "\"]"),
            "/credentialStatus",
            "{\"type\":\"BitstringStatusListEntry\"}");
    assertStep2(caseWith(sign(payload)).only(), "UNSUPPORTED_EXTENSION");
  }

  @Test
  @DisplayName("§10.2 / §8.3 AC-14: credentialStatus without E4 → excluded INVALID_VALUE")
  void statusWithoutE4() {
    assertStep2(
        caseWith(sign(a2With("/credentialStatus", "{\"type\":\"BitstringStatusListEntry\"}")))
            .only(),
        "INVALID_VALUE");
  }

  @Test
  @DisplayName(
      "§10.2 AC-15: a report failing step 2 is not inspected further (wrong subject not reported)")
  void stopAtFirstFailure() {
    Case c = new Case().request(r -> with(r, "/subject/assetId", "\"https://other.example/a\""));
    c.report(JWT, sign(jcs(a2()), "https://validator.example/issuer#key-9", 1));
    assertStep2(c.only(), "UNTRUSTED_ISSUER");
  }

  @Test
  @DisplayName("§10.2 AC-13: exactly one reason from the verifier's violations, in §10.2 order")
  void reasonOrder() {
    Violation ext = new Violation(ViolationCode.UNSUPPORTED_EXTENSION, "/x", "ext");
    Violation structure = new Violation(ViolationCode.MISSING_MEMBER, "/y", "missing");
    Violation time = new Violation(ViolationCode.INVALID_TIMESTAMP, "/z", "time");
    Violation key = new Violation(ViolationCode.UNKNOWN_KEY, "", "key");
    Violation syntax = new Violation(ViolationCode.JSON_SYNTAX, "", "syntax");
    Violation limit = new Violation(ViolationCode.RESOURCE_LIMIT, "", "limit");
    assertThat(ReportSteps.reason(List.of(ext, structure, key)).code())
        .isEqualTo(ReportReasonCode.UNTRUSTED_ISSUER);
    assertThat(ReportSteps.reason(List.of(ext, time, structure)).code())
        .isEqualTo(ReportReasonCode.INVALID_TIME);
    assertThat(ReportSteps.reason(List.of(ext, structure, time)).code())
        .isEqualTo(ReportReasonCode.INVALID_VALUE);
    assertThat(ReportSteps.reason(List.of(ext)).code())
        .isEqualTo(ReportReasonCode.UNSUPPORTED_EXTENSION);
    assertThat(ReportSteps.reason(List.of(syntax)).code())
        .isEqualTo(ReportReasonCode.INVALID_VALUE);
    assertThat(ReportSteps.reason(List.of(limit)).code())
        .isEqualTo(ReportReasonCode.RESOURCE_LIMIT);
    assertThat(
            Arrays.stream(
                    new ViolationCode[] {
                      ViolationCode.MALFORMED_JWS,
                      ViolationCode.INVALID_HEADER,
                      ViolationCode.UNSUPPORTED_ALGORITHM,
                      ViolationCode.INVALID_SIGNATURE
                    })
                .map(code -> ReportSteps.reason(List.of(ext, new Violation(code, "", "x"))).code()))
        .containsOnly(ReportReasonCode.INVALID_SIGNATURE);
  }
}
