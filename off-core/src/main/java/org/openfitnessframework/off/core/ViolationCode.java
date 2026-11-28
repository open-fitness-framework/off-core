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
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §4.1, §4.2</a>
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
  /** The operator is not allowed for the value type (§4.2). Maps to {@code INVALID_VALUE}. */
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
  SPEC_VERSION_MISMATCH(null);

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
