package org.openfitnessframework.off.core.eval;

/**
 * The reason codes for which steps 2–5 of the evaluation exclude or quarantine a report (OFF 0.3
 * §10.2, §11). Each is the specification's code, except {@link #REPORT_UNAVAILABLE}.
 *
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §10.2, §11</a>
 */
public enum ReportReasonCode {
  /**
   * The resolver does not have the report bytes (§10.2). Interim off-core code: the specification
   * defines no code for an unresolvable report, raised in <a
   * href="https://github.com/open-fitness-framework/off-specification/issues/19">off-specification#19</a>.
   */
  REPORT_UNAVAILABLE("REPORT_UNAVAILABLE"),
  /** The resolved bytes do not match the digest of the {@code ArtifactRef} (§4.3, §10.2). */
  DIGEST_MISMATCH("DIGEST_MISMATCH"),
  /** The report bytes exceed the per-artifact or a document limit (§4.1). */
  RESOURCE_LIMIT("RESOURCE_LIMIT"),
  /** The JWS form, header, algorithm or signature is invalid (§8.1). */
  INVALID_SIGNATURE("INVALID_SIGNATURE"),
  /** The policy pins no key for the issuer and {@code kid} (§8.1, §8.2). */
  UNTRUSTED_ISSUER("UNTRUSTED_ISSUER"),
  /** The credential is structurally invalid (§6.1–§6.4). */
  INVALID_VALUE("INVALID_VALUE"),
  /**
   * A time field of the credential is malformed or out of order (§6.1, §10.2), or the times of an
   * authenticated report are not in the order {@code startedAt} ≤ {@code endedAt} ≤ {@code
   * issuedAt} ≤ {@code evaluatedAt}.
   */
  INVALID_TIME("INVALID_TIME"),
  /** The report declares an extension; off-core supports none (§2.2, §10.2). */
  UNSUPPORTED_EXTENSION("UNSUPPORTED_EXTENSION"),
  /** The report's asset binding differs from the request's (§4.4). */
  SUBJECT_MISMATCH("SUBJECT_MISMATCH"),
  /** The report's scope differs from the request's (§4.5). */
  SCOPE_MISMATCH("SCOPE_MISMATCH"),
  /** {@code evaluatedAt} is before {@code validFrom} (§6.1, §10.2). */
  NOT_YET_VALID("NOT_YET_VALID"),
  /** {@code evaluatedAt} is equal to or after {@code validUntil} (§6.1, §10.2). */
  EXPIRED("EXPIRED"),
  /** The same issuer and report {@code id} identify different authenticated payloads (§10.2). */
  REPORT_ID_EQUIVOCATION("REPORT_ID_EQUIVOCATION");

  private final String specName;

  ReportReasonCode(String specName) {
    this.specName = specName;
  }

  /**
   * Returns the reason code as it appears in a decision.
   *
   * @return the reason code, e.g. {@code SUBJECT_MISMATCH}
   */
  public String specName() {
    return specName;
  }
}
