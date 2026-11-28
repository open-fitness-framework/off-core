package org.openfitnessframework.off.core.trust;

/**
 * The reason codes of trust policy checks, each the specification's code (OFF 0.3 §5.3, §8.2, §11).
 *
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §11</a>
 */
public enum TrustReasonCode {
  /** The report's issuer is not an effective issuer (§8.2, §5.3). */
  UNTRUSTED_ISSUER("UNTRUSTED_ISSUER"),
  /** The policy does not allow the report's issuer to assert the record's definition (§8.2). */
  UNAUTHORIZED_DEFINITION("UNAUTHORIZED_DEFINITION"),
  /** The assessment method is not an effective method (§5.3, §8.2). */
  METHOD_NOT_ALLOWED("METHOD_NOT_ALLOWED"),
  /**
   * The report's coverage kind is not an effective coverage kind (§5.3, §8.2). §11 lists the code
   * under extension E1; it is also used for a core report whose {@code complete} coverage is not
   * allowed, as raised in <a
   * href="https://github.com/open-fitness-framework/off-specification/issues/18">off-specification#18</a>.
   */
  COVERAGE_NOT_ALLOWED("COVERAGE_NOT_ALLOWED"),
  /** The assessment ended longer ago than the effective maximum age (§5.3, §8.2). */
  STALE_ASSESSMENT("STALE_ASSESSMENT"),
  /** The assessment ended after {@code evaluatedAt} (§10.2, §10.3). */
  INVALID_TIME("INVALID_TIME");

  private final String specName;

  TrustReasonCode(String specName) {
    this.specName = specName;
  }

  /**
   * Returns the specification's reason code, unchanged.
   *
   * @return the reason code, e.g. {@code UNTRUSTED_ISSUER}
   */
  public String specName() {
    return specName;
  }
}
