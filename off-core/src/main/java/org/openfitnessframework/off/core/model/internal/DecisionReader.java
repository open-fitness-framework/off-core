package org.openfitnessframework.off.core.model.internal;

import java.time.Instant;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.openfitnessframework.off.core.ViolationCode;
import org.openfitnessframework.off.core.json.JsonArray;
import org.openfitnessframework.off.core.json.JsonNull;
import org.openfitnessframework.off.core.json.JsonObject;
import org.openfitnessframework.off.core.json.JsonPointer;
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
 * its request and the decision's result against its outcomes belong to evaluation (PROJ-9,
 * PROJ-10).
 *
 * <p>Reason codes are checked against the closed list of §11 (off-specification#26): every code is
 * a listed code or an implementation code {@code X_…}; each {@code reasons} array, and the {@code
 * errors} of a decision, contain at least one listed code; the reasons of a requirement result
 * contain the code of its outcome and no code of another outcome.
 *
 * <p>A decision has no {@code requiredExtensions}: {@code advisory} and {@code statusChecks} are
 * extension members a decision may carry only when its request declares the extension (§11, decided
 * in <a
 * href="https://github.com/open-fitness-framework/off-specification/issues/11">off-specification#11</a>).
 * off-core supports no extension, so it rejects them, and the reason codes of E2 and E4, with
 * {@code UNSUPPORTED_EXTENSION}.
 */
public final class DecisionReader {

  /** The syntax of an implementation-specific reason code (§11): {@code X_} and capitals. */
  private static final Pattern X_CODE = Pattern.compile("X_[A-Z0-9_]+");

  /** The closed list of core reason codes (§11, decided in off-specification#26). */
  private static final Set<String> CORE_CODES =
      Set.of(
          // core input
          "INVALID_REQUEST",
          "INVALID_PROFILE",
          "POLICY_UNAVAILABLE",
          "UNSUPPORTED_EXTENSION",
          "RESOURCE_LIMIT",
          "REPORT_UNAVAILABLE",
          // core authentication
          "INVALID_SIGNATURE",
          "UNTRUSTED_ISSUER",
          "UNAUTHORIZED_DEFINITION",
          "REPORT_ID_EQUIVOCATION",
          // core applicability
          "SUBJECT_MISMATCH",
          "SCOPE_MISMATCH",
          "DEFINITION_MISMATCH",
          "PARAMETERS_MISMATCH",
          "METHOD_NOT_ALLOWED",
          "COVERAGE_NOT_ALLOWED",
          "UNSUPPORTED_DEFINITION",
          // core time
          "INVALID_TIME",
          "NOT_YET_VALID",
          "EXPIRED",
          "STALE_ASSESSMENT",
          // core observation
          "EXECUTION_ERROR",
          "INCONCLUSIVE",
          "NOT_EXECUTED",
          "INAPPLICABLE",
          "INVALID_VALUE",
          "UNIT_MISMATCH",
          "DIGEST_MISMATCH",
          // core outcome
          "NO_ADMISSIBLE_EVIDENCE",
          "PREDICATE_SATISFIED",
          "PREDICATE_VIOLATED",
          "CONFLICTING_EVIDENCE",
          // core generic
          "UNSPECIFIED");

  /** The reason codes of extensions E2 and E4 (§11), each with its extension. */
  private static final Map<String, String> EXTENSION_CODES =
      Map.of(
          "MISSING_EVIDENCE", Extensions.E2,
          "EVIDENCE_UNAVAILABLE", Extensions.E2,
          "REVOKED", Extensions.E4,
          "SUSPENDED", Extensions.E4,
          "STATUS_UNAVAILABLE", Extensions.E4,
          "STALE_STATUS", Extensions.E4,
          "STATUS_REQUIRED", Extensions.E4);

  /** The reason codes that explain each outcome (§11); UNKNOWN has two. */
  private static final Map<RequirementOutcome, Set<String>> OUTCOME_CODES =
      Map.of(
          RequirementOutcome.PASS, Set.of("PREDICATE_SATISFIED"),
          RequirementOutcome.FAIL, Set.of("PREDICATE_VIOLATED"),
          RequirementOutcome.CONFLICT, Set.of("CONFLICTING_EVIDENCE"),
          RequirementOutcome.UNKNOWN, Set.of("NO_ADMISSIBLE_EVIDENCE", "UNSUPPORTED_DEFINITION"));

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
    if (reportResources != null && complete(o, "reportResources", reportResources)) {
      // §9: entries with the same id must have the same digest
      Map<String, ArtifactRef> byId = new HashMap<>();
      for (int i = 0; i < reportResources.size(); i++) {
        ArtifactRef ref = reportResources.get(i);
        ArtifactRef first = byId.putIfAbsent(ref.id(), ref);
        if (first != null && !first.digest().equals(ref.digest())) {
          r.add(
              ViolationCode.INVALID_VALUE,
              JsonPointer.append(ReportReader.at(pointer, "reportResources"), i),
              "reportResources pins \"" + ref.id() + "\" with two different digests");
        }
      }
    }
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
    if (errors != null && complete(o, "errors", errors)) {
      requireListed(
          r, errors.stream().map(DecisionError::code).toList(), ReportReader.at(pointer, "errors"));
    }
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
    if (reasons != null && complete(o, "reasons", reasons)) {
      String reasonsPointer = ReportReader.at(pointer, "reasons");
      requireListed(r, reasons, reasonsPointer);
      if (outcome != null && reasons.stream().anyMatch(DecisionReader::listed)) {
        requireOutcomeCode(r, outcome, reasons, reasonsPointer);
      }
    }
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
    if (reasons != null && complete(o, "reasons", reasons)) {
      requireListed(r, reasons, ReportReader.at(pointer, "reasons"));
    }
    return r.ok(start)
        ? new ExcludedTraceEntry(
            Objects.requireNonNull(report), assertion, Objects.requireNonNull(reasons))
        : null;
  }

  /**
   * A reason code (§11): a code of the closed core list, or an implementation-specific code {@code
   * X_…}; an extension code needs its extension, which off-core does not support.
   */
  private static @Nullable String reasonCode(ReportReader r, JsonValue e, String pointer) {
    String s = r.stringElement(e, pointer);
    if (s == null) {
      return null;
    }
    if (CORE_CODES.contains(s) || X_CODE.matcher(s).matches()) {
      return s;
    }
    String extension = EXTENSION_CODES.get(s);
    if (extension != null) {
      // §11: an extension code only when the request declares the extension; off-core supports
      // none, as for advisory and statusChecks
      r.add(
          ViolationCode.UNSUPPORTED_EXTENSION,
          pointer,
          s + " belongs to extension " + extension + ", which off-core does not support");
    } else {
      r.add(
          ViolationCode.INVALID_REASON_CODE,
          pointer,
          "\"" + s + "\" is neither a reason code of §11 nor an implementation code X_…");
    }
    return null;
  }

  /**
   * Whether every element of the array {@code name} was read, so that set checks are meaningful.
   */
  private static boolean complete(JsonObject o, String name, List<?> values) {
    return o.members().get(name) instanceof JsonArray a && a.elements().size() == values.size();
  }

  /** Whether a code is one of the list of §11, not an implementation code. */
  private static boolean listed(String code) {
    return CORE_CODES.contains(code) || EXTENSION_CODES.containsKey(code);
  }

  /**
   * §11: implementation codes {@code X_…} come in addition to a listed code, never instead of it.
   *
   * @param codes the valid codes of a {@code reasons} array, or of all {@code errors}
   */
  private static void requireListed(ReportReader r, List<String> codes, String pointer) {
    if (!codes.isEmpty() && codes.stream().noneMatch(DecisionReader::listed)) {
      r.add(
          ViolationCode.INVALID_REASON_CODE,
          pointer,
          "implementation codes X_… need a reason code of §11 next to them");
    }
  }

  /** §11: the reasons of a requirement result explain its outcome, and no other outcome. */
  private static void requireOutcomeCode(
      ReportReader r, RequirementOutcome outcome, List<String> reasons, String pointer) {
    Set<String> own = Objects.requireNonNull(OUTCOME_CODES.get(outcome));
    if (reasons.stream().noneMatch(own::contains)) {
      r.add(
          ViolationCode.INVALID_REASON_CODE,
          pointer,
          "an outcome "
              + outcome.specName()
              + " needs the reason "
              + String.join(" or ", sorted(own)));
      return;
    }
    for (RequirementOutcome other : RequirementOutcome.values()) {
      if (other != outcome) {
        for (String code : sorted(Objects.requireNonNull(OUTCOME_CODES.get(other)))) {
          if (reasons.contains(code) && !own.contains(code)) {
            r.add(
                ViolationCode.INVALID_REASON_CODE,
                pointer,
                code + " explains an outcome " + other.specName() + ", not " + outcome.specName());
          }
        }
      }
    }
  }

  private static List<String> sorted(Set<String> codes) {
    return codes.stream().sorted().toList();
  }
}
