package org.openfitnessframework.off.core;

import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * All violation codes of off-core, each with its mapping to a reason code of the specification.
 *
 * <p>Codes whose spec reason code depends on where the problem occurs (for example a syntax error
 * in a request or in a profile) have no fixed mapping; the caller chooses the reason code, e.g.
 * {@code INVALID_REQUEST}, {@code INVALID_PROFILE} or {@code INVALID_SIGNATURE}.
 *
 * <p>Structural codes of OFF objects map to {@code INVALID_VALUE}, and {@code VALIDITY_ORDER} maps
 * to {@code INVALID_TIME}: a structurally invalid report is excluded with {@code INVALID_VALUE}, or
 * {@code INVALID_TIME} for a time field (§6.3, decided in <a
 * href="https://github.com/open-fitness-framework/off-specification/issues/11">off-specification#11</a>).
 *
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §4.1–§4.3</a>
 */
public enum ViolationCode {
  /** The bytes are not JSON (RFC 8259) as required by §4.1. Context-dependent reason code. */
  JSON_SYNTAX(null),
  /**
   * The bytes are not valid UTF-8 without BOM, or a string contains a lone surrogate (§4.1).
   * Context-dependent reason code.
   */
  INVALID_ENCODING(null),
  /** An object contains the same member name twice (§4.1). Context-dependent reason code. */
  DUPLICATE_MEMBER(null),
  /** A size, depth or count limit was exceeded (§4.1). Maps to {@code RESOURCE_LIMIT}. */
  RESOURCE_LIMIT("RESOURCE_LIMIT"),
  /**
   * A number in an integer-only subtree is not in plain integer notation (§4.1). Maps to {@code
   * INVALID_VALUE}.
   */
  NOT_AN_INTEGER("INVALID_VALUE"),
  /**
   * An integer is outside −9007199254740991 … 9007199254740991 (§4.1). Maps to {@code
   * INVALID_VALUE}.
   */
  INTEGER_OUT_OF_RANGE("INVALID_VALUE"),
  /** A {@code decimal} typed value string is malformed (§4.2). Maps to {@code INVALID_VALUE}. */
  INVALID_DECIMAL("INVALID_VALUE"),
  /** An {@code integer} typed value string is malformed (§4.2). Maps to {@code INVALID_VALUE}. */
  INVALID_INTEGER_STRING("INVALID_VALUE"),
  /** A typed value object is malformed (§4.2). Maps to {@code INVALID_VALUE}. */
  INVALID_TYPED_VALUE("INVALID_VALUE"),
  /** Two typed values of different types were compared (§4.2). Maps to {@code INVALID_VALUE}. */
  TYPE_MISMATCH("INVALID_VALUE"),
  /**
   * The operator is not allowed for the value type (§4.2), also in a profile condition (§5.2). Maps
   * to {@code INVALID_VALUE}.
   */
  OPERATOR_NOT_ALLOWED("INVALID_VALUE"),
  /** Two numeric typed values with different units were compared (§4.2). */
  UNIT_MISMATCH("UNIT_MISMATCH"),
  /** A timestamp is not {@code YYYY-MM-DDTHH:MM:SSZ} (§4.2). Maps to {@code INVALID_TIME}. */
  INVALID_TIMESTAMP("INVALID_TIME"),
  /** A duration is not a plain non-negative integer (§4.2). Maps to {@code INVALID_TIME}. */
  INVALID_DURATION("INVALID_TIME"),
  /** A value is not an absolute URI (§4.1). Context-dependent reason code. */
  INVALID_URI(null),
  /** A URI must be an HTTPS URI with a host and no userinfo (§4.1). Context-dependent. */
  HTTPS_REQUIRED(null),
  /** A local identifier does not match {@code [A-Za-z][A-Za-z0-9_-]*} (§4.1). Context-dependent. */
  INVALID_LOCAL_ID(null),
  /** {@code specVersion} is not exactly {@code 0.3-draft} (§4.1). Context-dependent. */
  SPEC_VERSION_MISMATCH(null),
  /**
   * A required member of an OFF object is missing (§4.3–§6.4). Maps to {@code INVALID_VALUE} per
   * §6.3 (decided in off-specification#11).
   */
  MISSING_MEMBER("INVALID_VALUE"),
  /**
   * An OFF object contains a member the specification does not define for it (§4.1, decided in
   * off-specification#10). Maps to {@code INVALID_VALUE} per §6.3 (decided in
   * off-specification#11).
   */
  UNKNOWN_MEMBER("INVALID_VALUE"),
  /**
   * A member has the wrong JSON type, including {@code null} (§4.1). Maps to {@code INVALID_VALUE}
   * per §6.3 (decided in off-specification#11).
   */
  WRONG_JSON_TYPE("INVALID_VALUE"),
  /**
   * An enumerated member is not exactly one of the specified strings (§4.1). Maps to {@code
   * INVALID_VALUE} per §6.3 (decided in off-specification#11).
   */
  INVALID_ENUM_VALUE("INVALID_VALUE"),
  /**
   * An array that must be non-empty is empty (§4.1, §6.2). Maps to {@code INVALID_VALUE} per §6.3
   * (decided in off-specification#11).
   */
  EMPTY_ARRAY("INVALID_VALUE"),
  /**
   * A local identifier occurs twice in its namespace (§4.1). Maps to {@code INVALID_VALUE} per §6.3
   * (decided in off-specification#11).
   */
  DUPLICATE_LOCAL_ID("INVALID_VALUE"),
  /**
   * A record names an evidence ID that the report does not contain (§6.3). Maps to {@code
   * INVALID_VALUE} per §6.3 (decided in off-specification#11).
   */
  UNRESOLVED_EVIDENCE_REF("INVALID_VALUE"),
  /**
   * A record does not have the members its kind requires or has members its kind forbids (§6.3).
   * Maps to {@code INVALID_VALUE} per §6.3 (decided in off-specification#11).
   */
  RECORD_FORM_MISMATCH("INVALID_VALUE"),
  /**
   * An automatic or semi-automatic assessment names no tool (§6.2). Maps to {@code INVALID_VALUE}
   * per §6.3 (decided in off-specification#11).
   */
  TOOL_REQUIRED("INVALID_VALUE"),
  /**
   * {@code @context} is not the fixed value of §6.1. Maps to {@code INVALID_VALUE} per §6.3
   * (decided in off-specification#11).
   */
  INVALID_CONTEXT("INVALID_VALUE"),
  /**
   * {@code type} is not {@code ["VerifiableCredential", "OffFitnessReportCredential"]} (§6.1). Maps
   * to {@code INVALID_VALUE} per §6.3 (decided in off-specification#11).
   */
  INVALID_CREDENTIAL_TYPE("INVALID_VALUE"),
  /**
   * {@code credentialSubject.id} differs from {@code subject.snapshotId} (§6.1). Maps to {@code
   * INVALID_VALUE} per §6.3 (decided in off-specification#11).
   */
  SUBJECT_ID_MISMATCH("INVALID_VALUE"),
  /**
   * A digest object does not have algorithm {@code sha-256} and 64 lowercase hexadecimal characters
   * (§4.3). Maps to {@code INVALID_VALUE} per §6.3 (decided in off-specification#11).
   */
  INVALID_DIGEST("INVALID_VALUE"),
  /**
   * A report identifier contains a fragment (§6.1, §6.2). Maps to {@code INVALID_VALUE} per §6.3
   * (decided in off-specification#11).
   */
  FRAGMENT_NOT_ALLOWED("INVALID_VALUE"),
  /**
   * A {@code mediaType} is not {@code type/subtype} with optional parameters (§6.4). Maps to {@code
   * INVALID_VALUE} per §6.3 (decided in off-specification#11).
   */
  INVALID_MEDIA_TYPE("INVALID_VALUE"),
  /**
   * A value breaks a rule not covered by a more specific code, e.g. an empty tool {@code version}
   * or a disallowed {@code result.reason} (§6.2, §6.3). Maps to {@code INVALID_VALUE}.
   */
  INVALID_VALUE("INVALID_VALUE"),
  /**
   * {@code requiredExtensions} lists the same extension twice (§2.2). Maps to {@code INVALID_VALUE}
   * per §6.3 (decided in off-specification#11).
   */
  DUPLICATE_EXTENSION("INVALID_VALUE"),
  /**
   * An extension field is used without its declaration in {@code requiredExtensions} (§2.2). Maps
   * to {@code INVALID_VALUE} per §6.3 (decided in off-specification#11).
   */
  UNDECLARED_EXTENSION("INVALID_VALUE"),
  /**
   * {@code validUntil} is not later than {@code validFrom} (§6.1), or in a report body {@code
   * startedAt} is later than {@code endedAt} or {@code endedAt} later than {@code issuedAt} (§6.2,
   * decided in off-specification#33). Maps to {@code INVALID_TIME} per §6.3 (decided in
   * off-specification#11).
   */
  VALIDITY_ORDER("INVALID_TIME"),
  /**
   * A declared extension is not supported; off-core supports none (§2.2). Maps to {@code
   * UNSUPPORTED_EXTENSION}.
   */
  UNSUPPORTED_EXTENSION("UNSUPPORTED_EXTENSION"),
  /**
   * A set-like array contains the same entry twice, or an issuer or key ID occurs twice in a trust
   * policy (§4.1, §5.3, §8.2, §11). Maps to {@code INVALID_VALUE} per §6.3 (decided in
   * off-specification#11).
   */
  DUPLICATE_ENTRY("INVALID_VALUE"),
  /**
   * The {@code minimum} of a definition's {@code range} is greater than its {@code maximum} (§7.1).
   * Maps to {@code INVALID_VALUE} per §6.3 (decided in off-specification#11).
   */
  INVALID_RANGE("INVALID_VALUE"),
  /**
   * A definition does not have the members its {@code kind} or {@code valueType} requires, or has
   * members they forbid (§7.1). Maps to {@code INVALID_VALUE} per §6.3 (decided in
   * off-specification#11).
   */
  DEFINITION_FORM_MISMATCH("INVALID_VALUE"),
  /**
   * A definition's {@code parameterSchema} is not a valid JSON Schema draft 2020-12 document
   * (§7.1). Maps to {@code INVALID_VALUE} per §6.3 (decided in off-specification#11).
   */
  INVALID_SCHEMA("INVALID_VALUE"),
  /**
   * A trust policy key is not an exact public P-256 JWK with a point on the curve, or contains a
   * private component (§8.2). Maps to {@code INVALID_VALUE} per §6.3 (decided in
   * off-specification#11).
   */
  INVALID_KEY("INVALID_VALUE"),
  /**
   * A decision's {@code result} or {@code errors} do not fit its {@code evaluationStatus} (§11).
   * Maps to {@code INVALID_VALUE} per §6.3 (decided in off-specification#11).
   */
  DECISION_FORM_MISMATCH("INVALID_VALUE"),
  /**
   * A reason code in a decision is neither in the closed list of §11 nor an implementation code
   * {@code X_…}, a {@code reasons} array or the {@code errors} have only implementation codes, or a
   * requirement result's reasons do not explain its outcome (§11, decided in off-specification#26).
   * Maps to {@code INVALID_VALUE} per §6.3 (decided in off-specification#11).
   */
  INVALID_REASON_CODE("INVALID_VALUE"),
  /**
   * A JSON tree cannot be written as JCS because a number is not a plain integer within
   * −9007199254740991 … 9007199254740991 (§4.1, RFC 8785). Maps to {@code INVALID_VALUE}.
   */
  NOT_CANONICALIZABLE("INVALID_VALUE"),
  /**
   * The SHA-256 of the bytes differs from the digest of the {@code ArtifactRef} (§4.3). Maps to
   * {@code DIGEST_MISMATCH}.
   */
  DIGEST_MISMATCH("DIGEST_MISMATCH"),
  /**
   * A {@code path} in an {@code artifacts.json} index is not a confined relative path: empty,
   * absolute, with a {@code .}, {@code ..} or empty segment, a backslash, a drive letter or a colon
   * (off-core index format, not defined by the specification). Maps to {@code INVALID_VALUE}.
   */
  INVALID_PATH("INVALID_VALUE"),
  /**
   * The bytes are not a JWS Compact Serialization: not exactly three non-empty parts separated by
   * {@code .}, or a part is not canonical base64url without padding (§8.1). Maps to {@code
   * INVALID_SIGNATURE}.
   */
  MALFORMED_JWS("INVALID_SIGNATURE"),
  /**
   * The protected header is not strict JSON, does not have exactly the members {@code alg}, {@code
   * typ}, {@code cty} and {@code kid}, or has a wrong {@code typ}, {@code cty} or {@code kid}
   * (§8.1). Maps to {@code INVALID_SIGNATURE}.
   */
  INVALID_HEADER("INVALID_SIGNATURE"),
  /**
   * The header {@code alg} is not exactly {@code ES256} (§8.1). Maps to {@code INVALID_SIGNATURE}.
   */
  UNSUPPORTED_ALGORITHM("INVALID_SIGNATURE"),
  /**
   * The key lookup knows no key for the issuer, {@code kid} and {@code alg} of the report (§8.1).
   * Maps to {@code UNTRUSTED_ISSUER}.
   */
  UNKNOWN_KEY("UNTRUSTED_ISSUER"),
  /**
   * The signature is not 64 bytes R‖S, R or S is not in 1 … n−1, or it does not verify with ES256
   * over the original bytes {@code header-b64 "." payload-b64} (§6.1, §8.1). Maps to {@code
   * INVALID_SIGNATURE}.
   */
  INVALID_SIGNATURE("INVALID_SIGNATURE"),
  /**
   * An artifact was not found by any resolver while building a set of supported definitions. A
   * configuration error of the set; context-dependent reason code.
   */
  NOT_FOUND(null),
  /**
   * The {@code id} of a supported definition document differs from the {@code id} of its {@code
   * ArtifactRef} (§7.1). A configuration error of the supported set; no spec reason code.
   */
  DEFINITION_ID_MISMATCH(null),
  /**
   * A definition plug-in declares another {@code ArtifactRef} than its entry. A configuration error
   * of the supported set; no spec reason code.
   */
  PLUGIN_MISMATCH(null),
  /**
   * A {@code parameterSchema} contains a {@code $ref}, {@code $dynamicRef} or {@code $schema} that
   * cannot be resolved inside the schema itself; off-core never loads remote resources (§7.1). A
   * configuration error of the supported set; no spec reason code.
   */
  UNRESOLVABLE_SCHEMA_REFERENCE(null),
  /**
   * A record's {@code kind} differs from its definition's {@code kind} (§6.3, §7.1). Maps to {@code
   * INVALID_VALUE} for records; for a requirement the profile is invalid ({@code INVALID_PROFILE}).
   */
  KIND_MISMATCH("INVALID_VALUE"),
  /**
   * {@code parameters} do not satisfy the definition's {@code parameterSchema} (§5.2, §6.3, §7.1).
   * Maps to {@code INVALID_VALUE} for records; {@code INVALID_PROFILE} for requirements.
   */
  SCHEMA_VIOLATION("INVALID_VALUE"),
  /**
   * A value's or {@code expected}'s {@code type} differs from the definition (§5.2, §6.3, §7.1).
   * Maps to {@code INVALID_VALUE} for records; {@code INVALID_PROFILE} for requirements.
   */
  VALUE_TYPE_MISMATCH("INVALID_VALUE"),
  /**
   * A completed measurement's value lies outside the definition's inclusive {@code range} (§7.1).
   * Maps to {@code INVALID_VALUE}.
   */
  OUT_OF_RANGE("INVALID_VALUE"),
  /**
   * A completed measurement's {@code details} lack a member named in the definition's {@code
   * requiredDetails} (§7.1). Maps to {@code INVALID_VALUE}.
   */
  MISSING_REQUIRED_DETAIL("INVALID_VALUE"),
  /**
   * A definition plug-in threw, or returned a problem with a code or pointer it may not use. Maps
   * to {@code EXECUTION_ERROR} for records; {@code INVALID_PROFILE} for requirements.
   */
  PLUGIN_FAILURE("EXECUTION_ERROR"),
  /**
   * A definition plug-in found a record that cannot be decided, e.g. a ratio with a zero
   * denominator (§7.3). Only plug-ins report it. Maps to {@code INCONCLUSIVE}.
   */
  INCONCLUSIVE("INCONCLUSIVE");

  private final @Nullable String specReasonCode;

  ViolationCode(@Nullable String specReasonCode) {
    this.specReasonCode = specReasonCode;
  }

  /**
   * Returns the specification reason code this code maps to.
   *
   * @return the spec reason code, or empty if the caller decides it from the context
   */
  public Optional<String> specReasonCode() {
    return Optional.ofNullable(specReasonCode);
  }
}
