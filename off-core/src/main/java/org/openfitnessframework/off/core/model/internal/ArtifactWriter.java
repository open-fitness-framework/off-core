package org.openfitnessframework.off.core.model.internal;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.openfitnessframework.off.core.OffCore;
import org.openfitnessframework.off.core.json.JsonNull;
import org.openfitnessframework.off.core.json.JsonNumber;
import org.openfitnessframework.off.core.json.JsonObject;
import org.openfitnessframework.off.core.json.JsonString;
import org.openfitnessframework.off.core.json.JsonValue;
import org.openfitnessframework.off.core.model.AcceptedTraceEntry;
import org.openfitnessframework.off.core.model.ArtifactRef;
import org.openfitnessframework.off.core.model.AssetBinding;
import org.openfitnessframework.off.core.model.Condition;
import org.openfitnessframework.off.core.model.CoverageKind;
import org.openfitnessframework.off.core.model.DecisionError;
import org.openfitnessframework.off.core.model.DecisionResult;
import org.openfitnessframework.off.core.model.EvaluationStatus;
import org.openfitnessframework.off.core.model.Evaluator;
import org.openfitnessframework.off.core.model.EvidenceAccess;
import org.openfitnessframework.off.core.model.EvidenceConstraints;
import org.openfitnessframework.off.core.model.ExcludedTraceEntry;
import org.openfitnessframework.off.core.model.KeyAlgorithm;
import org.openfitnessframework.off.core.model.PredicateResult;
import org.openfitnessframework.off.core.model.PublicKeyJwk;
import org.openfitnessframework.off.core.model.Purpose;
import org.openfitnessframework.off.core.model.RecordKind;
import org.openfitnessframework.off.core.model.Requirement;
import org.openfitnessframework.off.core.model.RequirementOutcome;
import org.openfitnessframework.off.core.model.RequirementResult;
import org.openfitnessframework.off.core.model.Scope;
import org.openfitnessframework.off.core.model.Statement;
import org.openfitnessframework.off.core.model.TrustedIssuer;
import org.openfitnessframework.off.core.model.TrustedKey;
import org.openfitnessframework.off.core.model.ValueRange;
import org.openfitnessframework.off.core.value.ComparisonOperator;
import org.openfitnessframework.off.core.value.TypedValue;
import org.openfitnessframework.off.core.value.ValueType;

/**
 * Writes the objects of §5, §7.1, §8.2, §9 and §11 (or builder fields) as JSON trees. Every
 * parameter may be {@code null}; a {@code null} value becomes an absent member (except the
 * decision's {@code result}, which is written as JSON {@code null}), so the checks report it
 * exactly like missing JSON.
 */
public final class ArtifactWriter {

  private ArtifactWriter() {}

  private static @Nullable JsonObject stringMap(@Nullable Map<String, String> map) {
    if (map == null) {
      return null;
    }
    Map<String, JsonValue> members = new LinkedHashMap<>();
    map.forEach((k, v) -> members.put(k, new JsonString(v)));
    return new JsonObject(members);
  }

  /**
   * Writes a {@code FitnessProfile} (§5.1).
   *
   * @param id the profile identity, an absolute URI
   * @param version the immutable version, non-empty
   * @param name the readable name, non-empty
   * @param purpose the purpose
   * @param requirements the requirements, at least one, unique IDs
   * @param requiredExtensions the extension declarations; {@code null} if absent, otherwise
   *     non-empty
   * @param classification optional informational metadata, a free JSON object
   * @return the JSON object
   */
  public static JsonObject fitnessProfile(
      @Nullable String id,
      @Nullable String version,
      @Nullable String name,
      @Nullable Purpose purpose,
      @Nullable List<Requirement> requirements,
      @Nullable List<String> requiredExtensions,
      @Nullable JsonObject classification) {
    return ReportWriter.object(
        "specVersion",
        new JsonString(OffCore.SPEC_VERSION),
        "type",
        new JsonString("FitnessProfile"),
        "id",
        ReportWriter.str(id),
        "version",
        ReportWriter.str(version),
        "name",
        ReportWriter.str(name),
        "purpose",
        purpose == null ? null : purpose.toJson(),
        "requirements",
        ReportWriter.array(requirements, Requirement::toJson),
        "requiredExtensions",
        ReportWriter.strings(requiredExtensions),
        "classification",
        classification);
  }

  /**
   * Writes a {@code Purpose} (§5.1).
   *
   * @param id the purpose identity, an absolute URI
   * @param description the human-readable description
   * @return the JSON object
   */
  public static JsonObject purpose(@Nullable String id, @Nullable String description) {
    return ReportWriter.object(
        "id", ReportWriter.str(id), "description", ReportWriter.str(description));
  }

  /**
   * Writes a {@code Requirement} (§5.2).
   *
   * @param id the local identifier
   * @param description the human-readable explanation
   * @param statement the pinned definition and its parameters
   * @param condition the condition applied to the comparison value
   * @param evidence optional evidence constraints
   * @return the JSON object
   */
  public static JsonObject requirement(
      @Nullable String id,
      @Nullable String description,
      @Nullable Statement statement,
      @Nullable Condition condition,
      @Nullable EvidenceConstraints evidence) {
    return ReportWriter.object(
        "id",
        ReportWriter.str(id),
        "description",
        ReportWriter.str(description),
        "statement",
        statement == null ? null : statement.toJson(),
        "condition",
        condition == null ? null : condition.toJson(),
        "evidence",
        evidence == null ? null : evidence.toJson());
  }

  /**
   * Writes a {@code Statement} (§5.2).
   *
   * @param definition the pinned criterion or metric
   * @param parameters the parameters, a free JSON object with integer-only numbers
   * @return the JSON object
   */
  public static JsonObject statement(
      @Nullable ArtifactRef definition, @Nullable JsonObject parameters) {
    return ReportWriter.object(
        "definition", definition == null ? null : definition.toJson(), "parameters", parameters);
  }

  /**
   * Writes a {@code Condition} (§5.2).
   *
   * @param operator the operator, allowed for the expected type
   * @param expected the expected typed value
   * @return the JSON object
   */
  public static JsonObject condition(
      @Nullable ComparisonOperator operator, @Nullable TypedValue expected) {
    return ReportWriter.object(
        "operator",
        operator == null ? null : new JsonString(operator.specName()),
        "expected",
        expected == null ? null : ReportWriter.typedValue(expected));
  }

  /**
   * Writes an {@code EvidenceConstraints} (§5.3).
   *
   * @param allowedIssuers optional non-empty set of HTTPS issuer URIs
   * @param allowedMethods optional non-empty set of pinned methods
   * @param maxAssessmentAgeSeconds optional maximum assessment age in seconds
   * @param allowedCoverage optional set of coverage kinds, may be empty
   * @param evidenceAccess optional evidence access level
   * @return the JSON object
   */
  public static JsonObject evidenceConstraints(
      @Nullable List<String> allowedIssuers,
      @Nullable List<ArtifactRef> allowedMethods,
      @Nullable Long maxAssessmentAgeSeconds,
      @Nullable List<CoverageKind> allowedCoverage,
      @Nullable EvidenceAccess evidenceAccess) {
    return ReportWriter.object(
        "allowedIssuers",
        ReportWriter.strings(allowedIssuers),
        "allowedMethods",
        ReportWriter.array(allowedMethods, ArtifactRef::toJson),
        "maxAssessmentAgeSeconds",
        maxAssessmentAgeSeconds == null ? null : new JsonNumber(maxAssessmentAgeSeconds.toString()),
        "allowedCoverage",
        ReportWriter.array(allowedCoverage, v -> new JsonString(v.specName())),
        "evidenceAccess",
        evidenceAccess == null ? null : new JsonString(evidenceAccess.specName()));
  }

  /**
   * Writes an {@code AssertionDefinition} (§7.1).
   *
   * @param id the definition identity, an absolute URI
   * @param version the immutable version, non-empty
   * @param kind {@code test} or {@code measurement}
   * @param name the readable name, non-empty
   * @param assessedProperty the property or event assessed, non-empty
   * @param parameterSchema the JSON Schema (draft 2020-12) for {@code parameters}
   * @param interpretation the interpretation, non-empty
   * @param indeterminateCases the indeterminate cases, may be empty
   * @param valueType the value type; required for a measurement, absent for a test
   * @param unit the unit URI; required for {@code decimal} and {@code integer}, otherwise absent
   * @param range the optional inclusive range of a numeric measurement
   * @param requiredDetails optional required {@code details} members with their descriptions
   * @param dependencies optional semantically relevant dependencies
   * @param dimension optional DQV dimension URI
   * @return the JSON object
   */
  public static JsonObject assertionDefinition(
      @Nullable String id,
      @Nullable String version,
      @Nullable RecordKind kind,
      @Nullable String name,
      @Nullable String assessedProperty,
      @Nullable JsonObject parameterSchema,
      @Nullable String interpretation,
      @Nullable List<String> indeterminateCases,
      @Nullable ValueType valueType,
      @Nullable String unit,
      @Nullable ValueRange range,
      @Nullable Map<String, String> requiredDetails,
      @Nullable List<ArtifactRef> dependencies,
      @Nullable String dimension) {
    return ReportWriter.object(
        "specVersion",
        new JsonString(OffCore.SPEC_VERSION),
        "type",
        new JsonString("AssertionDefinition"),
        "id",
        ReportWriter.str(id),
        "version",
        ReportWriter.str(version),
        "kind",
        kind == null ? null : new JsonString(kind.specName()),
        "name",
        ReportWriter.str(name),
        "assessedProperty",
        ReportWriter.str(assessedProperty),
        "parameterSchema",
        parameterSchema,
        "interpretation",
        ReportWriter.str(interpretation),
        "indeterminateCases",
        ReportWriter.strings(indeterminateCases),
        "valueType",
        valueType == null ? null : new JsonString(valueType.specName()),
        "unit",
        ReportWriter.str(unit),
        "range",
        range == null ? null : range.toJson(),
        "requiredDetails",
        stringMap(requiredDetails),
        "dependencies",
        ReportWriter.array(dependencies, ArtifactRef::toJson),
        "dimension",
        ReportWriter.str(dimension));
  }

  /**
   * Writes a {@code ValueRange} (§7.1).
   *
   * @param minimum the optional inclusive minimum, a value string
   * @param maximum the optional inclusive maximum, a value string
   * @return the JSON object
   */
  public static JsonObject valueRange(@Nullable String minimum, @Nullable String maximum) {
    return ReportWriter.object(
        "minimum",
        minimum == null ? null : new JsonString(minimum),
        "maximum",
        maximum == null ? null : new JsonString(maximum));
  }

  /**
   * Writes a {@code TrustPolicy} (§8.2).
   *
   * @param id the policy identity, an absolute URI
   * @param version the immutable version, non-empty
   * @param trustedIssuers the trusted issuers, at least one, unique issuers and key IDs
   * @param allowedMethods optional non-empty set of pinned methods
   * @param maxAssessmentAgeSeconds optional maximum assessment age in seconds
   * @param allowedCoverage optional set of coverage kinds, may be empty
   * @param evidenceAccess optional evidence access level
   * @param requiredExtensions the extension declarations; {@code null} if absent
   * @return the JSON object
   */
  public static JsonObject trustPolicy(
      @Nullable String id,
      @Nullable String version,
      @Nullable List<TrustedIssuer> trustedIssuers,
      @Nullable List<ArtifactRef> allowedMethods,
      @Nullable Long maxAssessmentAgeSeconds,
      @Nullable List<CoverageKind> allowedCoverage,
      @Nullable EvidenceAccess evidenceAccess,
      @Nullable List<String> requiredExtensions) {
    return ReportWriter.object(
        "specVersion",
        new JsonString(OffCore.SPEC_VERSION),
        "type",
        new JsonString("TrustPolicy"),
        "id",
        ReportWriter.str(id),
        "version",
        ReportWriter.str(version),
        "trustedIssuers",
        ReportWriter.array(trustedIssuers, TrustedIssuer::toJson),
        "allowedMethods",
        ReportWriter.array(allowedMethods, ArtifactRef::toJson),
        "maxAssessmentAgeSeconds",
        maxAssessmentAgeSeconds == null ? null : new JsonNumber(maxAssessmentAgeSeconds.toString()),
        "allowedCoverage",
        ReportWriter.array(allowedCoverage, v -> new JsonString(v.specName())),
        "evidenceAccess",
        evidenceAccess == null ? null : new JsonString(evidenceAccess.specName()),
        "requiredExtensions",
        ReportWriter.strings(requiredExtensions));
  }

  /**
   * Writes a {@code TrustedIssuer} (§8.2).
   *
   * @param issuer the HTTPS issuer identity
   * @param keys the keys, at least one
   * @param allowedDefinitions the definitions this issuer may assert, a non-empty set
   * @return the JSON object
   */
  public static JsonObject trustedIssuer(
      @Nullable String issuer,
      @Nullable List<TrustedKey> keys,
      @Nullable List<ArtifactRef> allowedDefinitions) {
    return ReportWriter.object(
        "issuer",
        ReportWriter.str(issuer),
        "keys",
        ReportWriter.array(keys, TrustedKey::toJson),
        "allowedDefinitions",
        ReportWriter.array(allowedDefinitions, ArtifactRef::toJson));
  }

  /**
   * Writes a {@code TrustedKey} (§8.2).
   *
   * @param id the key identifier (JWS {@code kid}), an HTTPS URI, fragment allowed
   * @param algorithm the algorithm, {@code ES256}
   * @param key the public P-256 key
   * @return the JSON object
   */
  public static JsonObject trustedKey(
      @Nullable String id, @Nullable KeyAlgorithm algorithm, @Nullable PublicKeyJwk key) {
    return ReportWriter.object(
        "id",
        ReportWriter.str(id),
        "algorithm",
        algorithm == null ? null : new JsonString(algorithm.specName()),
        "key",
        key == null ? null : key.toJson());
  }

  /**
   * Writes a {@code PublicKeyJwk} (§8.2).
   *
   * @param x the x coordinate, base64url without padding, 32 bytes
   * @param y the y coordinate, base64url without padding, 32 bytes
   * @return the JSON object
   */
  public static JsonObject publicKeyJwk(@Nullable String x, @Nullable String y) {
    return ReportWriter.object(
        "kty",
        new JsonString("EC"),
        "crv",
        new JsonString("P-256"),
        "x",
        ReportWriter.str(x),
        "y",
        ReportWriter.str(y));
  }

  /**
   * Writes an {@code EvaluationRequest} (§9).
   *
   * @param id the request identity, an absolute URI
   * @param subject the snapshot to evaluate
   * @param scope the scope, always whole
   * @param purpose the purpose URI
   * @param profile the pinned profile
   * @param trustPolicy the pinned trust policy
   * @param evaluatedAt the evaluation instant
   * @param reportResources the pinned report bytes, may be empty, duplicates allowed
   * @param requiredExtensions the extension declarations; {@code null} if absent
   * @return the JSON object
   */
  public static JsonObject evaluationRequest(
      @Nullable String id,
      @Nullable AssetBinding subject,
      @Nullable Scope scope,
      @Nullable String purpose,
      @Nullable ArtifactRef profile,
      @Nullable ArtifactRef trustPolicy,
      @Nullable Instant evaluatedAt,
      @Nullable List<ArtifactRef> reportResources,
      @Nullable List<String> requiredExtensions) {
    return ReportWriter.object(
        "specVersion",
        new JsonString(OffCore.SPEC_VERSION),
        "type",
        new JsonString("EvaluationRequest"),
        "id",
        ReportWriter.str(id),
        "subject",
        subject == null ? null : subject.toJson(),
        "scope",
        scope == null ? null : scope.toJson(),
        "purpose",
        ReportWriter.str(purpose),
        "profile",
        profile == null ? null : profile.toJson(),
        "trustPolicy",
        trustPolicy == null ? null : trustPolicy.toJson(),
        "evaluatedAt",
        ReportWriter.time(evaluatedAt),
        "reportResources",
        ReportWriter.array(reportResources, ArtifactRef::toJson),
        "requiredExtensions",
        ReportWriter.strings(requiredExtensions));
  }

  /**
   * Writes a {@code FitnessDecision} (§11).
   *
   * @param id the decision identity, an absolute URI
   * @param request the pinned evaluation request
   * @param evaluator the evaluator
   * @param decidedAt the time of the decision
   * @param evaluationStatus the evaluation status
   * @param result the result; {@code null} exactly when the evaluation failed
   * @param requirementResults the requirement results, unique IDs
   * @param errors the errors; empty exactly when the status is {@code completed}
   * @param limitations the material bounds of the decision
   * @return the JSON object
   */
  public static JsonObject fitnessDecision(
      @Nullable String id,
      @Nullable ArtifactRef request,
      @Nullable Evaluator evaluator,
      @Nullable Instant decidedAt,
      @Nullable EvaluationStatus evaluationStatus,
      @Nullable DecisionResult result,
      @Nullable List<RequirementResult> requirementResults,
      @Nullable List<DecisionError> errors,
      @Nullable List<String> limitations) {
    return ReportWriter.object(
        "specVersion",
        new JsonString(OffCore.SPEC_VERSION),
        "type",
        new JsonString("FitnessDecision"),
        "id",
        ReportWriter.str(id),
        "request",
        request == null ? null : request.toJson(),
        "evaluator",
        evaluator == null ? null : evaluator.toJson(),
        "decidedAt",
        ReportWriter.time(decidedAt),
        "evaluationStatus",
        evaluationStatus == null ? null : new JsonString(evaluationStatus.specName()),
        "result",
        result == null ? JsonNull.INSTANCE : new JsonString(result.specName()),
        "requirementResults",
        ReportWriter.array(requirementResults, RequirementResult::toJson),
        "errors",
        ReportWriter.array(errors, DecisionError::toJson),
        "limitations",
        ReportWriter.strings(limitations));
  }

  /**
   * Writes an {@code Evaluator} (§11).
   *
   * @param id the evaluator identity, an absolute URI
   * @param version the evaluator version, non-empty
   * @return the JSON object
   */
  public static JsonObject evaluator(@Nullable String id, @Nullable String version) {
    return ReportWriter.object("id", ReportWriter.str(id), "version", ReportWriter.str(version));
  }

  /**
   * Writes a {@code DecisionError} (§11).
   *
   * @param code the machine-readable reason code
   * @param message the human-readable message
   * @return the JSON object
   */
  public static JsonObject decisionError(@Nullable String code, @Nullable String message) {
    return ReportWriter.object(
        "code", ReportWriter.str(code), "message", ReportWriter.str(message));
  }

  /**
   * Writes a {@code RequirementResult} (§11).
   *
   * @param id the requirement's local identifier
   * @param outcome the outcome
   * @param reasons the reason codes, a non-empty set
   * @param acceptedTrace the decisive records
   * @param excludedTrace the excluded reports or records
   * @return the JSON object
   */
  public static JsonObject requirementResult(
      @Nullable String id,
      @Nullable RequirementOutcome outcome,
      @Nullable List<String> reasons,
      @Nullable List<AcceptedTraceEntry> acceptedTrace,
      @Nullable List<ExcludedTraceEntry> excludedTrace) {
    return ReportWriter.object(
        "id",
        ReportWriter.str(id),
        "outcome",
        outcome == null ? null : new JsonString(outcome.specName()),
        "reasons",
        ReportWriter.strings(reasons),
        "acceptedTrace",
        ReportWriter.array(acceptedTrace, AcceptedTraceEntry::toJson),
        "excludedTrace",
        ReportWriter.array(excludedTrace, ExcludedTraceEntry::toJson));
  }

  /**
   * Writes an {@code AcceptedTraceEntry} (§11).
   *
   * @param report the report {@code id}, an HTTPS URI without fragment
   * @param assertion the record's local identifier
   * @param predicate the predicate result
   * @return the JSON object
   */
  public static JsonObject acceptedTraceEntry(
      @Nullable String report, @Nullable String assertion, @Nullable PredicateResult predicate) {
    return ReportWriter.object(
        "report",
        ReportWriter.str(report),
        "assertion",
        ReportWriter.str(assertion),
        "predicate",
        predicate == null ? null : new JsonString(predicate.specName()));
  }

  /**
   * Writes an {@code ExcludedTraceEntry} (§11).
   *
   * @param report the report {@code id}, an HTTPS URI without fragment
   * @param assertion the record's local identifier, where applicable
   * @param reasons the reason codes, at least one
   * @return the JSON object
   */
  public static JsonObject excludedTraceEntry(
      @Nullable String report, @Nullable String assertion, @Nullable List<String> reasons) {
    return ReportWriter.object(
        "report",
        ReportWriter.str(report),
        "assertion",
        ReportWriter.str(assertion),
        "reasons",
        ReportWriter.strings(reasons));
  }
}
