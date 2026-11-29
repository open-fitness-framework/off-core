package org.openfitnessframework.off.conformance;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.Violation;
import org.openfitnessframework.off.core.ViolationCode;
import org.openfitnessframework.off.core.jose.ReportVerifier;
import org.openfitnessframework.off.core.jose.VerifiedReport;
import org.openfitnessframework.off.core.json.JsonArray;
import org.openfitnessframework.off.core.json.JsonBoolean;
import org.openfitnessframework.off.core.json.JsonString;
import org.openfitnessframework.off.core.json.JsonValue;
import org.openfitnessframework.off.core.model.ArtifactRef;
import org.openfitnessframework.off.core.model.TrustPolicy;
import org.openfitnessframework.off.core.trust.TrustPolicies;

/**
 * {@code verify} (class core-verifier): verifies the report JWS (PROJ-6) with the key lookup of the
 * given trust policy (PROJ-8) and reports spec reason codes plus off-core detail codes (AC-12,
 * AC-13).
 *
 * <p>Mapping per violation: {@code UNKNOWN_KEY} → {@code UNTRUSTED_ISSUER}; {@code MALFORMED_JWS},
 * {@code INVALID_HEADER}, {@code UNSUPPORTED_ALGORITHM}, {@code INVALID_SIGNATURE} → {@code
 * INVALID_SIGNATURE}; every other code → its {@link ViolationCode#specReasonCode()}, {@code
 * INVALID_VALUE} for context-dependent codes (the rule of PROJ-10 report exclusion). An invalid
 * policy gives {@code POLICY_UNAVAILABLE} with the policy's violations as details.
 */
final class VerifyCommand {

  private static final Set<ViolationCode> SIGNATURE_CODES =
      Set.of(
          ViolationCode.MALFORMED_JWS,
          ViolationCode.INVALID_HEADER,
          ViolationCode.UNSUPPORTED_ALGORITHM,
          ViolationCode.INVALID_SIGNATURE);

  private VerifyCommand() {}

  static JsonValue run(CaseDirectory caseDir) {
    ArtifactRef reportRef = caseDir.ref("report");
    ArtifactRef policyRef = caseDir.ref("trustPolicy");
    byte[] jws = caseDir.bytes(reportRef, CaseDirectory.pointer("report"));
    byte[] policyBytes = caseDir.bytes(policyRef, CaseDirectory.pointer("trustPolicy"));

    Validation<TrustPolicy> policy = TrustPolicy.read(policyBytes);
    if (!policy.isValid()) {
      return rejected(List.of("POLICY_UNAVAILABLE"), policy.violations());
    }
    Validation<VerifiedReport> verified =
        ReportVerifier.verify(jws, TrustPolicies.keyLookup(policy.value()));
    if (verified.isValid()) {
      return Results.object("accepted", JsonBoolean.TRUE);
    }
    Set<String> reasons = new LinkedHashSet<>();
    for (Violation v : verified.violations()) {
      reasons.add(reasonCode(v.code()));
    }
    return rejected(List.copyOf(reasons), verified.violations());
  }

  /** The spec reason code of one verification violation. */
  static String reasonCode(ViolationCode code) {
    if (code == ViolationCode.UNKNOWN_KEY) {
      return "UNTRUSTED_ISSUER";
    }
    if (SIGNATURE_CODES.contains(code)) {
      return "INVALID_SIGNATURE";
    }
    return code.specReasonCode().orElse("INVALID_VALUE");
  }

  private static JsonValue rejected(List<String> reasons, List<Violation> violations) {
    List<JsonValue> details = new ArrayList<>();
    for (Violation v : violations) {
      details.add(
          Results.object(
              "code", new JsonString(v.code().name()), "pointer", new JsonString(v.pointer())));
    }
    return Results.object(
        "accepted",
        JsonBoolean.FALSE,
        "reasons",
        Results.strings(reasons),
        "details",
        new JsonArray(details));
  }
}
