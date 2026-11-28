package org.openfitnessframework.off.core.model.internal;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.openfitnessframework.off.core.ViolationCode;
import org.openfitnessframework.off.core.json.JsonArray;
import org.openfitnessframework.off.core.json.JsonNull;
import org.openfitnessframework.off.core.json.JsonObject;
import org.openfitnessframework.off.core.json.JsonString;
import org.openfitnessframework.off.core.json.JsonValue;
import org.openfitnessframework.off.core.model.AcceptedTraceEntry;
import org.openfitnessframework.off.core.model.ArtifactRef;
import org.openfitnessframework.off.core.model.AssetBinding;
import org.openfitnessframework.off.core.model.DecisionError;
import org.openfitnessframework.off.core.model.DecisionResult;
import org.openfitnessframework.off.core.model.EvaluationRequest;
import org.openfitnessframework.off.core.model.EvaluationStatus;
import org.openfitnessframework.off.core.model.Evaluator;
import org.openfitnessframework.off.core.model.ExcludedTraceEntry;
import org.openfitnessframework.off.core.model.Extensions;
import org.openfitnessframework.off.core.model.FitnessDecision;
import org.openfitnessframework.off.core.model.PredicateResult;
import org.openfitnessframework.off.core.model.RequirementOutcome;
import org.openfitnessframework.off.core.model.RequirementResult;
import org.openfitnessframework.off.core.model.Scope;

/**
 * Structural checks of evaluation requests (§9) and fitness decisions (§11).
 *
 * <p>Only checks within one object: the request's purpose against the profile, the decision against
 * its request and the outcome semantics belong to evaluation (PROJ-9, PROJ-10).
 *
 * <p>A decision has no {@code requiredExtensions}: {@code advisory} and {@code statusChecks} are
 * extension members a decision may carry only when its request declares the extension (§11, decided
 * in <a
 * href="https://github.com/open-fitness-framework/off-specification/issues/11">off-specification#11</a>).
 * off-core supports no extension, so it rejects them with {@code UNSUPPORTED_EXTENSION}.
 */
public final class DecisionReader {

  /** The syntax of a reason code (§11); codes are not checked against a list. */
  private static final Pattern REASON_CODE = Pattern.compile("[A-Z][A-Z0-9_]*");

  private DecisionReader() {}

  /**
   * Reads an evaluation request (§9).
   *
   * @param r the reader
   * @param node the node
   * @param pointer its pointer
   * @return the request, or {@code null}
   */
  public static @Nullable EvaluationRequest readRequest(
      ReportReader r, JsonValue node, String pointer) {
    int start = r.out.size();
    JsonObject o = r.object(node, pointer);
    if (o == null) {
      return null;
    }
    r.members(
        o,
        pointer,
        List.of(
            "specVersion",
            "type",
            "id",
            "subject",
            "scope",
            "purpose",
            "profile",
            "trustPolicy",
            "evaluatedAt",
            "reportResources"),
        List.of("requiredExtensions", "verificationResources"));
    Set<String> declared = ReportReader.declared(o);
    r.header(o, pointer, "EvaluationRequest");
    String id = r.absoluteUri(o, pointer, "id");
    AssetBinding subject = r.child(o, pointer, "subject", ReportReader::readAssetBinding);
    Scope scope = r.child(o, pointer, "scope", (reader, n, p) -> reader.readScope(n, p, declared));
    String purpose = r.absoluteUri(o, pointer, "purpose");
    ArtifactRef profile = r.child(o, pointer, "profile", ReportReader::readArtifactRef);
    ArtifactRef trustPolicy = r.child(o, pointer, "trustPolicy", ReportReader::readArtifactRef);
    Instant evaluatedAt = r.timestamp(o, pointer, "evaluatedAt");
    // §11: duplicates in reportResources are accounted for during evaluation
    List<ArtifactRef> reportResources =
        r.list(o, pointer, "reportResources", false, false, ReportReader::readArtifactRef);
    List<String> requiredExtensions = r.extensionDeclarations(o, pointer);
    if (o.members().containsKey("verificationResources") && !declared.contains(Extensions.E5)) {
      // §9.1: extension E5 field, not validated further
      r.undeclared(
          ReportReader.at(pointer, "verificationResources"),
          "verificationResources",
          Extensions.E5);
    }
    return r.ok(start)
        ? new EvaluationRequest(
            Objects.requireNonNull(id),
            Objects.requireNonNull(subject),
            Objects.requireNonNull(scope),
            Objects.requireNonNull(purpose),
            Objects.requireNonNull(profile),
            Objects.requireNonNull(trustPolicy),
            Objects.requireNonNull(evaluatedAt),
            Objects.requireNonNull(reportResources),
            requiredExtensions)
        : null;
  }

  /**
   * Reads a fitness decision (§11).
   *
   * @param r the reader
   * @param node the node
   * @param pointer its pointer
   * @return the decision, or {@code null}
   */
  public static @Nullable FitnessDecision readDecision(
      ReportReader r, JsonValue node, String pointer) {
    int start = r.out.size();
    JsonObject o = r.object(node, pointer);
    if (o == null) {
      return null;
    }
    r.members(
        o,
        pointer,
        List.of(
            "specVersion",
            "type",
            "id",
            "request",
            "evaluator",
            "decidedAt",
            "evaluationStatus",
            "result",
            "requirementResults",
            "errors",
            "limitations"),
        List.of("statusChecks"));
    r.header(o, pointer, "FitnessDecision");
    String id = r.absoluteUri(o, pointer, "id");
    ArtifactRef request = r.child(o, pointer, "request", ReportReader::readArtifactRef);
    Evaluator evaluator = r.child(o, pointer, "evaluator", DecisionReader::readEvaluator);
    Instant decidedAt = r.timestamp(o, pointer, "decidedAt");
    EvaluationStatus status =
        r.enumValue(
            o, pointer, "evaluationStatus", EvaluationStatus::fromSpecName, "completed, error");

    JsonValue resultNode = o.members().get("result");
    DecisionResult result = null;
    boolean resultValid = resultNode instanceof JsonNull;
    if (resultNode != null && !resultValid) {
      result =
          r.enumValue(
              o, pointer, "result", DecisionResult::fromSpecName, "FIT, NOT_FIT, NOT_ASSESSABLE");
      resultValid = result != null;
    }

    Set<String> ids = new HashSet<>();
    List<RequirementResult> requirementResults =
        r.list(
            o,
            pointer,
            "requirementResults",
            false,
            false,
            (reader, e, p) -> {
              if (e instanceof JsonObject rr
                  && rr.members().get("id") instanceof JsonString s
                  && !ids.add(s.value())) {
                reader.add(
                    ViolationCode.DUPLICATE_LOCAL_ID,
                    ReportReader.at(p, "id"),
                    "requirement result ID \"" + s.value() + "\" occurs twice in the decision");
              }
              return readRequirementResult(reader, e, p);
            });
    JsonArray errorsNode = o.members().get("errors") instanceof JsonArray a ? a : null;
    List<DecisionError> errors =
        r.list(o, pointer, "errors", false, false, DecisionReader::readError);
    List<String> limitations =
        r.list(o, pointer, "limitations", false, false, ReportReader::stringElement);

    if (status != null && resultValid) {
      // §11: result and errors must fit the evaluation status
      boolean completed = status == EvaluationStatus.COMPLETED;
      if (completed && result == null) {
        mismatch(r, ReportReader.at(pointer, "result"), "a completed evaluation needs a result");
      } else if (!completed && result != null) {
        mismatch(r, ReportReader.at(pointer, "result"), "an evaluation error has result null");
      }
    }
    if (status != null && errorsNode != null) {
      boolean completed = status == EvaluationStatus.COMPLETED;
      if (completed && !errorsNode.elements().isEmpty()) {
        mismatch(r, ReportReader.at(pointer, "errors"), "a completed evaluation has no errors");
      } else if (!completed && errorsNode.elements().isEmpty()) {
        mismatch(
            r, ReportReader.at(pointer, "errors"), "an evaluation error needs at least one error");
      }
    }
    if (o.members().containsKey("statusChecks")) {
      // §11 / §8.3: an E4 member, allowed only when the request declares E4 (decided in
      // off-specification#11); off-core supports no extension
      r.add(
          ViolationCode.UNSUPPORTED_EXTENSION,
          ReportReader.at(pointer, "statusChecks"),
          "statusChecks belongs to extension "
              + Extensions.E4
              + ", which off-core does not support");
    }
    return r.ok(start)
        ? new FitnessDecision(
            Objects.requireNonNull(id),
            Objects.requireNonNull(request),
            Objects.requireNonNull(evaluator),
            Objects.requireNonNull(decidedAt),
            Objects.requireNonNull(status),
            result,
            Objects.requireNonNull(requirementResults),
            Objects.requireNonNull(errors),
            Objects.requireNonNull(limitations))
        : null;
  }

  private static void mismatch(ReportReader r, String pointer, String message) {
    r.add(ViolationCode.DECISION_FORM_MISMATCH, pointer, message);
  }

  /**
   * Reads the evaluator of a decision (§11).
   *
   * @param r the reader
   * @param node the node
   * @param pointer its pointer
   * @return the evaluator, or {@code null}
   */
  public static @Nullable Evaluator readEvaluator(ReportReader r, JsonValue node, String pointer) {
    int start = r.out.size();
    JsonObject o = r.object(node, pointer);
    if (o == null) {
      return null;
    }
    r.members(o, pointer, List.of("id", "version"), ReportReader.NONE);
    String id = r.absoluteUri(o, pointer, "id");
    String version = r.nonEmptyString(o, pointer, "version");
    return r.ok(start)
        ? new Evaluator(Objects.requireNonNull(id), Objects.requireNonNull(version))
        : null;
  }

  /**
   * Reads an {@code errors} entry of a decision (§11).
   *
   * @param r the reader
   * @param node the node
   * @param pointer its pointer
   * @return the error, or {@code null}
   */
  public static @Nullable DecisionError readError(ReportReader r, JsonValue node, String pointer) {
    int start = r.out.size();
    JsonObject o = r.object(node, pointer);
    if (o == null) {
      return null;
    }
    r.members(o, pointer, List.of("code", "message"), ReportReader.NONE);
    JsonValue codeNode = o.members().get("code");
    String code =
        codeNode == null ? null : reasonCode(r, codeNode, ReportReader.at(pointer, "code"));
    String message = r.string(o, pointer, "message");
    return r.ok(start)
        ? new DecisionError(Objects.requireNonNull(code), Objects.requireNonNull(message))
        : null;
  }

  /**
   * Reads a requirement result (§11).
   *
   * @param r the reader
   * @param node the node
   * @param pointer its pointer
   * @return the result, or {@code null}
   */
  public static @Nullable RequirementResult readRequirementResult(
      ReportReader r, JsonValue node, String pointer) {
    int start = r.out.size();
    JsonObject o = r.object(node, pointer);
    if (o == null) {
      return null;
    }
    r.members(
        o,
        pointer,
        List.of("id", "outcome", "reasons", "acceptedTrace", "excludedTrace"),
        List.of("advisory"));
    String id = r.localId(o, pointer, "id");
    RequirementOutcome outcome =
        r.enumValue(
            o,
            pointer,
            "outcome",
            RequirementOutcome::fromSpecName,
            "PASS, FAIL, UNKNOWN, CONFLICT");
    List<String> reasons = r.list(o, pointer, "reasons", true, true, DecisionReader::reasonCode);
    List<AcceptedTraceEntry> accepted =
        r.list(o, pointer, "acceptedTrace", false, false, DecisionReader::readAccepted);
    List<ExcludedTraceEntry> excluded =
        r.list(o, pointer, "excludedTrace", false, false, DecisionReader::readExcluded);
    if (o.members().containsKey("advisory")) {
      // §11 / §5.4.1: an E3 member, allowed only when the request declares E3 (decided in
      // off-specification#11); off-core supports no extension
      r.add(
          ViolationCode.UNSUPPORTED_EXTENSION,
          ReportReader.at(pointer, "advisory"),
          "advisory belongs to extension " + Extensions.E3 + ", which off-core does not support");
    }
    return r.ok(start)
        ? new RequirementResult(
            Objects.requireNonNull(id),
            Objects.requireNonNull(outcome),
            Objects.requireNonNull(reasons),
            Objects.requireNonNull(accepted),
            Objects.requireNonNull(excluded))
        : null;
  }

  /**
   * Reads an {@code acceptedTrace} entry (§11).
   *
   * @param r the reader
   * @param node the node
   * @param pointer its pointer
   * @return the entry, or {@code null}
   */
  public static @Nullable AcceptedTraceEntry readAccepted(
      ReportReader r, JsonValue node, String pointer) {
    int start = r.out.size();
    JsonObject o = r.object(node, pointer);
    if (o == null) {
      return null;
    }
    r.members(o, pointer, List.of("report", "assertion", "predicate"), ReportReader.NONE);
    String report = r.httpsUri(o, pointer, "report", false);
    String assertion = r.localId(o, pointer, "assertion");
    PredicateResult predicate =
        r.enumValue(o, pointer, "predicate", PredicateResult::fromSpecName, "PASS, FAIL");
    return r.ok(start)
        ? new AcceptedTraceEntry(
            Objects.requireNonNull(report),
            Objects.requireNonNull(assertion),
            Objects.requireNonNull(predicate))
        : null;
  }

  /**
   * Reads an {@code excludedTrace} entry (§11).
   *
   * @param r the reader
   * @param node the node
   * @param pointer its pointer
   * @return the entry, or {@code null}
   */
  public static @Nullable ExcludedTraceEntry readExcluded(
      ReportReader r, JsonValue node, String pointer) {
    int start = r.out.size();
    JsonObject o = r.object(node, pointer);
    if (o == null) {
      return null;
    }
    r.members(o, pointer, List.of("report", "reasons"), List.of("assertion"));
    String report = r.httpsUri(o, pointer, "report", false);
    String assertion = r.localId(o, pointer, "assertion");
    List<String> reasons = r.list(o, pointer, "reasons", true, false, DecisionReader::reasonCode);
    return r.ok(start)
        ? new ExcludedTraceEntry(
            Objects.requireNonNull(report), assertion, Objects.requireNonNull(reasons))
        : null;
  }

  /** A reason code: a string matching {@code [A-Z][A-Z0-9_]*}. */
  private static @Nullable String reasonCode(ReportReader r, JsonValue e, String pointer) {
    String s = r.stringElement(e, pointer);
    if (s == null) {
      return null;
    }
    if (!REASON_CODE.matcher(s).matches()) {
      r.add(
          ViolationCode.INVALID_REASON_CODE,
          pointer,
          "reason code must match [A-Z][A-Z0-9_]*, found \"" + s + "\"");
      return null;
    }
    return s;
  }
}
