package org.openfitnessframework.off.conformance;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.Violation;
import org.openfitnessframework.off.core.json.JsonArray;
import org.openfitnessframework.off.core.json.JsonBoolean;
import org.openfitnessframework.off.core.json.JsonString;
import org.openfitnessframework.off.core.json.JsonValue;
import org.openfitnessframework.off.core.model.ArtifactRef;
import org.openfitnessframework.off.core.model.AssertionDefinition;
import org.openfitnessframework.off.core.model.EvaluationRequest;
import org.openfitnessframework.off.core.model.FitnessDecision;
import org.openfitnessframework.off.core.model.FitnessProfile;
import org.openfitnessframework.off.core.model.FitnessReport;
import org.openfitnessframework.off.core.model.FitnessReportCredential;
import org.openfitnessframework.off.core.model.TrustPolicy;

/**
 * {@code validate} (class core-validator): reads an object with the PROJ-4/PROJ-15 reader of its
 * {@code type} and reports each violation with its spec reason code, off-core detail code and
 * pointer, in the reader's order (AC-14).
 *
 * <p>{@code code} is the {@link org.openfitnessframework.off.core.ViolationCode#specReasonCode()
 * mapping}; a context-dependent code gets the code of the type: {@code EvaluationRequest} → {@code
 * INVALID_REQUEST}, {@code FitnessProfile} and {@code AssertionDefinition} → {@code
 * INVALID_PROFILE}, {@code TrustPolicy} → {@code POLICY_UNAVAILABLE}, all others → {@code
 * INVALID_VALUE}.
 */
final class ValidateCommand {

  /** A reader and the reason code of context-dependent violations. */
  private record Type(Function<byte[], Validation<?>> reader, String contextCode) {}

  private static final Map<String, Type> TYPES =
      Map.of(
          "FitnessProfile", new Type(FitnessProfile::read, "INVALID_PROFILE"),
          "AssertionDefinition", new Type(AssertionDefinition::read, "INVALID_PROFILE"),
          "TrustPolicy", new Type(TrustPolicy::read, "POLICY_UNAVAILABLE"),
          "EvaluationRequest", new Type(EvaluationRequest::read, "INVALID_REQUEST"),
          "FitnessDecision", new Type(FitnessDecision::read, "INVALID_VALUE"),
          "FitnessReport", new Type(FitnessReport::read, "INVALID_VALUE"),
          "FitnessReportCredential", new Type(FitnessReportCredential::read, "INVALID_VALUE"));

  private ValidateCommand() {}

  static JsonValue run(CaseDirectory caseDir) {
    String name = caseDir.string("type");
    Type type = TYPES.get(name);
    if (type == null) {
      throw new CaseException(
          CaseDirectory.pointer("type") + " is not a supported object type: " + name);
    }
    ArtifactRef ref = caseDir.ref("object");
    Validation<?> read = type.reader().apply(caseDir.bytes(ref, CaseDirectory.pointer("object")));
    if (read.isValid()) {
      return Results.object("valid", JsonBoolean.TRUE);
    }
    List<JsonValue> errors = new ArrayList<>();
    for (Violation v : read.violations()) {
      errors.add(
          Results.object(
              "code", new JsonString(v.code().specReasonCode().orElse(type.contextCode())),
              "detail", new JsonString(v.code().name()),
              "pointer", new JsonString(v.pointer())));
    }
    return Results.object("valid", JsonBoolean.FALSE, "errors", new JsonArray(errors));
  }
}
