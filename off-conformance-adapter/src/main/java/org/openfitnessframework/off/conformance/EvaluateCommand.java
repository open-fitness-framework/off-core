package org.openfitnessframework.off.conformance;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.canon.Digests;
import org.openfitnessframework.off.core.definition.DefinitionEntry;
import org.openfitnessframework.off.core.definition.SupportedDefinitions;
import org.openfitnessframework.off.core.eval.EvaluationLimits;
import org.openfitnessframework.off.core.eval.Evaluator;
import org.openfitnessframework.off.core.json.JsonObject;
import org.openfitnessframework.off.core.json.JsonPointer;
import org.openfitnessframework.off.core.json.JsonString;
import org.openfitnessframework.off.core.json.JsonValue;
import org.openfitnessframework.off.core.json.OffJson;
import org.openfitnessframework.off.core.model.ArtifactRef;
import org.openfitnessframework.off.core.model.EvaluationRequest;
import org.openfitnessframework.off.core.value.Timestamps;

/**
 * {@code evaluate} (class core-evaluator): runs the PROJ-10 {@link Evaluator} with a deterministic
 * decision {@code id}, {@code decidedAt} and evaluator identity (AC-9 – AC-11, AC-17).
 */
final class EvaluateCommand {

  /** The evaluator {@code id} of every decision the adapter writes. */
  static final String EVALUATOR_ID = "urn:off-core:conformance-adapter";

  /** Prefix of the decision {@code id}, followed by the SHA-256 hex of the request bytes. */
  static final String DECISION_ID_PREFIX = "urn:off-core:decision:";

  /**
   * {@code decidedAt} when the request bytes have no valid {@code evaluatedAt}, so the evaluation
   * instant is unknown.
   */
  static final Instant UNKNOWN_EVALUATED_AT = Instant.EPOCH;

  /**
   * Stands in for the request's {@code trustPolicy} when the request cannot be read and the case
   * names no authorized policies; evaluation stops at the request and never reaches it.
   */
  static final ArtifactRef NO_POLICY =
      new ArtifactRef(EVALUATOR_ID + ":no-policy", Digests.sha256(new byte[0]));

  private static final EvaluationLimits LIMITS = EvaluationLimits.DEFAULTS;

  private EvaluateCommand() {}

  static JsonValue run(CaseDirectory caseDir) {
    ArtifactRef requestRef = caseDir.ref("request");
    byte[] bytes = caseDir.bytes(requestRef, CaseDirectory.pointer("request"));
    EvaluationRequest request = readable(bytes);
    Instant decidedAt = request == null ? evaluatedAt(bytes) : request.evaluatedAt();

    List<ArtifactRef> authorized = caseDir.refs("authorizedTrustPolicies");
    if (authorized == null) {
      authorized = List.of(request == null ? NO_POLICY : request.trustPolicy());
    } else if (authorized.isEmpty()) {
      throw new CaseException(
          CaseDirectory.pointer("authorizedTrustPolicies")
              + " is empty; the evaluator needs at least one authorized trust policy");
    } else {
      inputs(caseDir, authorized, "authorizedTrustPolicies");
    }

    Evaluator evaluator =
        Evaluator.create(caseDir.resolver(), authorized, definitions(caseDir), LIMITS, identity());
    String decisionId = DECISION_ID_PREFIX + Digests.sha256(bytes).value();
    return evaluator.evaluate(requestRef, decisionId, decidedAt).toJson();
  }

  /** The evaluator identity: fixed {@code id} and the off-core version (AC-10). */
  static org.openfitnessframework.off.core.model.Evaluator identity() {
    return org.openfitnessframework.off.core.model.Evaluator.of(
            EVALUATOR_ID, AdapterVersion.VERSION)
        .value();
  }

  /** The request, if the bytes read as a valid request within the evaluator's limits. */
  private static @Nullable EvaluationRequest readable(byte[] bytes) {
    if (bytes.length > LIMITS.documentLimits().maxDocumentBytes()) {
      return null;
    }
    Validation<EvaluationRequest> read = EvaluationRequest.read(bytes, LIMITS.documentLimits());
    return read.isValid() ? read.value() : null;
  }

  /**
   * The {@code evaluatedAt} of a request that does not read as a valid request: taken when the
   * bytes are a JSON object whose {@code evaluatedAt} is a valid timestamp, so that {@code
   * decidedAt} does not precede it (OFF §11); otherwise {@link #UNKNOWN_EVALUATED_AT}.
   */
  private static Instant evaluatedAt(byte[] bytes) {
    if (bytes.length > LIMITS.documentLimits().maxDocumentBytes()) {
      return UNKNOWN_EVALUATED_AT;
    }
    Validation<JsonValue> json = OffJson.parse(bytes, LIMITS.documentLimits());
    if (json.isValid()
        && json.value() instanceof JsonObject object
        && object.members().get("evaluatedAt") instanceof JsonString value) {
      Validation<Instant> instant = Timestamps.parse(value.value(), "/evaluatedAt");
      if (instant.isValid()) {
        return instant.value();
      }
    }
    return UNKNOWN_EVALUATED_AT;
  }

  /** AC-17: listed definitions are "generic only", except the one with the adapter's plug-in. */
  private static SupportedDefinitions definitions(CaseDirectory caseDir) {
    List<ArtifactRef> listed = caseDir.refs("supportedDefinitions");
    List<DefinitionEntry> entries = new ArrayList<>();
    if (listed != null) {
      List<byte[]> bytes = inputs(caseDir, listed, "supportedDefinitions");
      for (int i = 0; i < listed.size(); i++) {
        ArtifactRef ref = listed.get(i);
        entries.add(
            ref.equals(HeightCompletenessPlugin.REF)
                ? DefinitionEntry.withPlugin(ref, bytes.get(i), new HeightCompletenessPlugin())
                : DefinitionEntry.genericOnly(ref, bytes.get(i)));
      }
    }
    Validation<SupportedDefinitions> set = SupportedDefinitions.build(entries);
    if (!set.isValid()) {
      throw CaseException.of(
          CaseDirectory.pointer("supportedDefinitions") + " are not a valid supported set",
          set.violations());
    }
    return set.value();
  }

  /** Resolves every listed input; a missing or mismatched one is a case error (AC-3). */
  private static List<byte[]> inputs(CaseDirectory caseDir, List<ArtifactRef> refs, String name) {
    List<byte[]> bytes = new ArrayList<>();
    for (int i = 0; i < refs.size(); i++) {
      bytes.add(caseDir.bytes(refs.get(i), JsonPointer.append(CaseDirectory.pointer(name), i)));
    }
    return bytes;
  }
}
