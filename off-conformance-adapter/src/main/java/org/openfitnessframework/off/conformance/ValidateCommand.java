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
 * mapping}; a violation without one (JSON syntax, encoding, duplicate member, URI, local id, spec
 * version, …) is reported with {@code INVALID_VALUE}, whatever the type. OFF §4.1 (decided in
 * off-specification#31): an object rejected under §4.1 or §4.2 is reported by its defect,
 * INVALID_VALUE or INVALID_TIME; INVALID_REQUEST, INVALID_PROFILE and POLICY_UNAVAILABLE only name
 * the input that makes an evaluation fail (§10.1), so {@code validate} never reports them.
 */
final class ValidateCommand {

  /** The code of a violation that has no spec reason code of its own (OFF §4.1). */
  static final String DEFECT_CODE = "INVALID_VALUE";

  private static final Map<String, Function<byte[], Validation<?>>> TYPES =
      Map.of(
          "FitnessProfile", FitnessProfile::read,
          "AssertionDefinition", AssertionDefinition::read,
          "TrustPolicy", TrustPolicy::read,
          "EvaluationRequest", EvaluationRequest::read,
          "FitnessDecision", FitnessDecision::read,
          "FitnessReport", FitnessReport::read,
          "FitnessReportCredential", FitnessReportCredential::read);

  private ValidateCommand() {}

  static JsonValue run(CaseDirectory caseDir) {
    String name = caseDir.string("type");
    Function<byte[], Validation<?>> reader = TYPES.get(name);
    if (reader == null) {
      throw new CaseException(
          CaseDirectory.pointer("type") + " is not a supported object type: " + name);
    }
    ArtifactRef ref = caseDir.ref("object");
    Validation<?> read = reader.apply(caseDir.bytes(ref, CaseDirectory.pointer("object")));
    if (read.isValid()) {
      return Results.object("valid", JsonBoolean.TRUE);
    }
    List<JsonValue> errors = new ArrayList<>();
    for (Violation v : read.violations()) {
      errors.add(
          Results.object(
              "code", new JsonString(v.code().specReasonCode().orElse(DEFECT_CODE)),
              "detail", new JsonString(v.code().name()),
              "pointer", new JsonString(v.pointer())));
    }
    return Results.object("valid", JsonBoolean.FALSE, "errors", new JsonArray(errors));
  }
}
