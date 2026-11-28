package org.openfitnessframework.off.core.model.internal;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;
import org.openfitnessframework.off.core.OffCore;
import org.openfitnessframework.off.core.json.JsonArray;
import org.openfitnessframework.off.core.json.JsonBoolean;
import org.openfitnessframework.off.core.json.JsonObject;
import org.openfitnessframework.off.core.json.JsonString;
import org.openfitnessframework.off.core.json.JsonValue;
import org.openfitnessframework.off.core.model.ArtifactRef;
import org.openfitnessframework.off.core.model.AssertionRecord;
import org.openfitnessframework.off.core.model.Assessment;
import org.openfitnessframework.off.core.model.AssessmentMode;
import org.openfitnessframework.off.core.model.AssetBinding;
import org.openfitnessframework.off.core.model.Coverage;
import org.openfitnessframework.off.core.model.CoverageKind;
import org.openfitnessframework.off.core.model.Digest;
import org.openfitnessframework.off.core.model.DigestKind;
import org.openfitnessframework.off.core.model.EvidenceItem;
import org.openfitnessframework.off.core.model.EvidenceRole;
import org.openfitnessframework.off.core.model.ExecutionStatus;
import org.openfitnessframework.off.core.model.FitnessReport;
import org.openfitnessframework.off.core.model.Outcome;
import org.openfitnessframework.off.core.model.RecordKind;
import org.openfitnessframework.off.core.model.ResultReason;
import org.openfitnessframework.off.core.model.Scope;
import org.openfitnessframework.off.core.model.ScopeKind;
import org.openfitnessframework.off.core.model.TestResult;
import org.openfitnessframework.off.core.model.Tool;
import org.openfitnessframework.off.core.value.Timestamps;
import org.openfitnessframework.off.core.value.TypedValue;
import org.openfitnessframework.off.core.value.ValueType;

/**
 * Writes model components (or builder fields) as JSON trees. Every parameter may be {@code null}; a
 * {@code null} value becomes an absent member, so the checks of {@link ReportReader} report it
 * exactly like missing JSON.
 */
public final class ReportWriter {

  /** The first {@code @context} entry (§6.1). */
  public static final String VC_CONTEXT = "https://www.w3.org/ns/credentials/v2";

  /** The second {@code @context} entry, the fixed inline context of §6.1. */
  public static final JsonObject INLINE_CONTEXT =
      object(
          "OffFitnessReportCredential",
          new JsonString("https://www.open-fitness-framework.org/spec/0.3/FitnessReportCredential"),
          "OffAssetSnapshot",
          new JsonString("https://www.open-fitness-framework.org/spec/0.3/AssetSnapshot"),
          "offReport",
          object(
              "@id",
              new JsonString("https://www.open-fitness-framework.org/spec/0.3/report"),
              "@type",
              new JsonString("@json")));

  /** The exact {@code @context} value (§6.1). */
  public static final JsonArray CONTEXT =
      new JsonArray(List.of(new JsonString(VC_CONTEXT), INLINE_CONTEXT));

  /** The exact credential {@code type} value (§6.1). */
  public static final JsonArray CREDENTIAL_TYPE =
      new JsonArray(
          List.of(
              new JsonString("VerifiableCredential"),
              new JsonString("OffFitnessReportCredential")));

  /** The {@code credentialSubject.type} value (§6.1). */
  public static final String SUBJECT_TYPE = "OffAssetSnapshot";

  private ReportWriter() {}

  /** Builds an object from name/value pairs; {@code null} values are left out. */
  private static JsonObject object(@Nullable Object... namesAndValues) {
    Map<String, JsonValue> members = new LinkedHashMap<>();
    for (int i = 0; i < namesAndValues.length; i += 2) {
      Object value = namesAndValues[i + 1];
      if (value != null) {
        members.put(String.valueOf(namesAndValues[i]), (JsonValue) value);
      }
    }
    return new JsonObject(members);
  }

  private static @Nullable JsonString str(@Nullable String s) {
    return s == null ? null : new JsonString(s);
  }

  /**
   * Writes a timestamp; an instant that cannot be a timestamp (fractional seconds, outside the
   * years 0001–9999) is written in ISO form so that reading reports {@code INVALID_TIMESTAMP}.
   */
  private static @Nullable JsonString time(@Nullable Instant instant) {
    if (instant == null) {
      return null;
    }
    try {
      return new JsonString(Timestamps.format(instant));
    } catch (IllegalArgumentException e) {
      return new JsonString(instant.toString());
    }
  }

  private static <T> @Nullable JsonArray array(
      @Nullable List<T> list, Function<T, JsonValue> mapper) {
    if (list == null) {
      return null;
    }
    List<JsonValue> elements = new ArrayList<>(list.size());
    for (T element : list) {
      elements.add(mapper.apply(element));
    }
    return new JsonArray(elements);
  }

  private static @Nullable JsonArray strings(@Nullable List<String> list) {
    return array(list, JsonString::new);
  }

  /**
   * Writes a digest object (§4.3).
   *
   * @param algorithm the algorithm
   * @param value the hexadecimal value
   * @return the JSON object
   */
  public static JsonObject digest(@Nullable String algorithm, @Nullable String value) {
    return object("algorithm", str(algorithm), "value", str(value));
  }

  /**
   * Writes an {@code ArtifactRef} (§4.3).
   *
   * @param id the identifier
   * @param digest the digest
   * @return the JSON object
   */
  public static JsonObject artifactRef(@Nullable String id, @Nullable Digest digest) {
    return object("id", str(id), "digest", digest == null ? null : digest.toJson());
  }

  private static @Nullable JsonObject ref(@Nullable ArtifactRef ref) {
    return ref == null ? null : ref.toJson();
  }

  /**
   * Writes an asset binding (§4.4).
   *
   * @param assetId the asset identifier
   * @param representationId the representation identifier
   * @param snapshotId the snapshot identifier
   * @param digestKind the digest kind
   * @param digest the digest
   * @return the JSON object
   */
  public static JsonObject assetBinding(
      @Nullable String assetId,
      @Nullable String representationId,
      @Nullable String snapshotId,
      @Nullable DigestKind digestKind,
      @Nullable Digest digest) {
    return object(
        "assetId",
        str(assetId),
        "representationId",
        str(representationId),
        "snapshotId",
        str(snapshotId),
        "digestKind",
        digestKind == null ? null : new JsonString(digestKind.specName()),
        "digest",
        digest == null ? null : digest.toJson());
  }

  /**
   * Writes a scope object (§4.5).
   *
   * @param kind the kind
   * @return the JSON object
   */
  public static JsonObject scope(@Nullable ScopeKind kind) {
    return object("kind", kind == null ? null : new JsonString(kind.specName()));
  }

  /**
   * Writes a coverage object (§4.5).
   *
   * @param kind the kind
   * @return the JSON object
   */
  public static JsonObject coverage(@Nullable CoverageKind kind) {
    return object("kind", kind == null ? null : new JsonString(kind.specName()));
  }

  /**
   * Writes a tool entry (§6.2).
   *
   * @param id the tool identifier
   * @param version the version
   * @return the JSON object
   */
  public static JsonObject tool(@Nullable String id, @Nullable String version) {
    return object("id", str(id), "version", str(version));
  }

  /**
   * Writes an assessment object (§6.2).
   *
   * @param id execution identity
   * @param operator responsible party
   * @param mode EARL mode
   * @param method pinned procedure
   * @param startedAt optional start time
   * @param endedAt completion time
   * @param tools tools
   * @param configuration optional configuration
   * @return the JSON object
   */
  public static JsonObject assessment(
      @Nullable String id,
      @Nullable String operator,
      @Nullable AssessmentMode mode,
      @Nullable ArtifactRef method,
      @Nullable Instant startedAt,
      @Nullable Instant endedAt,
      @Nullable List<Tool> tools,
      @Nullable ArtifactRef configuration) {
    return object(
        "id",
        str(id),
        "operator",
        str(operator),
        "mode",
        mode == null ? null : new JsonString(mode.specName()),
        "method",
        ref(method),
        "endedAt",
        time(endedAt),
        "tools",
        array(tools, Tool::toJson),
        "startedAt",
        time(startedAt),
        "configuration",
        ref(configuration));
  }

  /**
   * Writes a test result (§6.3).
   *
   * @param outcome the outcome
   * @param reason the optional reason
   * @return the JSON object
   */
  public static JsonObject testResult(@Nullable Outcome outcome, @Nullable ResultReason reason) {
    return object(
        "outcome",
        outcome == null ? null : new JsonString(outcome.specName()),
        "reason",
        reason == null ? null : new JsonString(reason.specName()));
  }

  /**
   * Writes a typed value (§4.2) with its original value text.
   *
   * @param value the typed value
   * @return the JSON object
   */
  public static JsonObject typedValue(TypedValue value) {
    JsonValue v =
        value.type() == ValueType.BOOLEAN
            ? (value.booleanValue() ? JsonBoolean.TRUE : JsonBoolean.FALSE)
            : new JsonString(value.value());
    return object(
        "type", new JsonString(value.type().specName()), "value", v, "unit", str(value.unit()));
  }

  /**
   * Writes an assertion record (§6.3).
   *
   * @param id local identifier
   * @param kind record kind
   * @param definition pinned definition
   * @param parameters parameters
   * @param assertedBy optional assertor
   * @param result test result
   * @param executionStatus measurement status
   * @param value measurement value
   * @param details optional details
   * @param evidence evidence IDs
   * @param limitations limitations
   * @return the JSON object
   */
  public static JsonObject assertionRecord(
      @Nullable String id,
      @Nullable RecordKind kind,
      @Nullable ArtifactRef definition,
      @Nullable JsonObject parameters,
      @Nullable String assertedBy,
      @Nullable TestResult result,
      @Nullable ExecutionStatus executionStatus,
      @Nullable TypedValue value,
      @Nullable JsonObject details,
      @Nullable List<String> evidence,
      @Nullable List<String> limitations) {
    return object(
        "id",
        str(id),
        "kind",
        kind == null ? null : new JsonString(kind.specName()),
        "definition",
        ref(definition),
        "parameters",
        parameters,
        "assertedBy",
        str(assertedBy),
        "result",
        result == null ? null : result.toJson(),
        "executionStatus",
        executionStatus == null ? null : new JsonString(executionStatus.specName()),
        "value",
        value == null ? null : typedValue(value),
        "details",
        details,
        "evidence",
        strings(evidence),
        "limitations",
        strings(limitations));
  }

  /**
   * Writes an evidence item (§6.4).
   *
   * @param id local identifier
   * @param resource pinned artifact
   * @param href retrieval location
   * @param mediaType media type
   * @param role role
   * @param description optional description
   * @return the JSON object
   */
  public static JsonObject evidenceItem(
      @Nullable String id,
      @Nullable ArtifactRef resource,
      @Nullable String href,
      @Nullable String mediaType,
      @Nullable EvidenceRole role,
      @Nullable String description) {
    return object(
        "id",
        str(id),
        "resource",
        ref(resource),
        "href",
        str(href),
        "mediaType",
        str(mediaType),
        "role",
        role == null ? null : new JsonString(role.specName()),
        "description",
        str(description));
  }

  /**
   * Writes a report body (§6.2); {@code specVersion} is always {@value OffCore#SPEC_VERSION}.
   *
   * @param subject asset binding
   * @param scope scope
   * @param coverage coverage
   * @param issuedAt issuance time
   * @param assessment assessment
   * @param assertions records
   * @param evidence evidence items
   * @param requiredExtensions optional extension declarations ({@code null} = absent)
   * @param corrects optional corrected report
   * @return the JSON object
   */
  public static JsonObject report(
      @Nullable AssetBinding subject,
      @Nullable Scope scope,
      @Nullable Coverage coverage,
      @Nullable Instant issuedAt,
      @Nullable Assessment assessment,
      @Nullable List<AssertionRecord> assertions,
      @Nullable List<EvidenceItem> evidence,
      @Nullable List<String> requiredExtensions,
      @Nullable String corrects) {
    return object(
        "specVersion",
        new JsonString(OffCore.SPEC_VERSION),
        "subject",
        subject == null ? null : subject.toJson(),
        "scope",
        scope == null ? null : scope.toJson(),
        "coverage",
        coverage == null ? null : coverage.toJson(),
        "issuedAt",
        time(issuedAt),
        "assessment",
        assessment == null ? null : assessment.toJson(),
        "assertions",
        array(assertions, AssertionRecord::toJson),
        "evidence",
        array(evidence, EvidenceItem::toJson),
        "requiredExtensions",
        strings(requiredExtensions),
        "corrects",
        str(corrects));
  }

  /**
   * Writes a report credential payload (§6.1) with the fixed {@code @context} and {@code type};
   * {@code credentialSubject.id} is the report's {@code subject.snapshotId}.
   *
   * @param id report identifier
   * @param issuer issuer
   * @param validFrom start of validity
   * @param validUntil optional end of validity
   * @param offReport report body
   * @return the JSON object
   */
  public static JsonObject credential(
      @Nullable String id,
      @Nullable String issuer,
      @Nullable Instant validFrom,
      @Nullable Instant validUntil,
      @Nullable FitnessReport offReport) {
    JsonObject subject =
        object(
            "id",
            offReport == null ? null : new JsonString(offReport.subject().snapshotId()),
            "type",
            new JsonString(SUBJECT_TYPE),
            "offReport",
            offReport == null ? null : offReport.toJson());
    return object(
        "@context",
        CONTEXT,
        "id",
        str(id),
        "type",
        CREDENTIAL_TYPE,
        "issuer",
        str(issuer),
        "validFrom",
        time(validFrom),
        "validUntil",
        time(validUntil),
        "credentialSubject",
        subject);
  }
}
