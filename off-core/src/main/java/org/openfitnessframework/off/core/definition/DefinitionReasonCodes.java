package org.openfitnessframework.off.core.definition;

import java.util.Objects;
import java.util.Optional;
import org.openfitnessframework.off.core.ViolationCode;

/**
 * The mapping of the codes of this package to spec reason codes (OFF 0.3 §5.2, §7.1, §11).
 *
 * <table>
 *   <caption>Codes and spec reason codes</caption>
 *   <tr><th>Code</th><th>Record</th><th>Requirement</th></tr>
 *   <tr><td>{@code KIND_MISMATCH}, {@code SCHEMA_VIOLATION}, {@code VALUE_TYPE_MISMATCH}, {@code
 *       OUT_OF_RANGE}, {@code MISSING_REQUIRED_DETAIL}, {@code INVALID_VALUE}</td>
 *       <td>{@code INVALID_VALUE}</td><td>{@code INVALID_PROFILE}</td></tr>
 *   <tr><td>{@code UNIT_MISMATCH}</td><td>{@code UNIT_MISMATCH}</td>
 *       <td>{@code INVALID_PROFILE}</td></tr>
 *   <tr><td>{@code INCONCLUSIVE} (plug-in only)</td><td>{@code INCONCLUSIVE}</td><td>—</td></tr>
 *   <tr><td>{@code PLUGIN_FAILURE}</td><td>{@code EXECUTION_ERROR}</td>
 *       <td>{@code INVALID_PROFILE}</td></tr>
 *   <tr><td>{@code DEFINITION_ID_MISMATCH}, {@code PLUGIN_MISMATCH}, {@code
 *       UNRESOLVABLE_SCHEMA_REFERENCE}, {@code NOT_FOUND}</td>
 *       <td colspan="2">configuration errors of the supported set, no spec reason code</td></tr>
 * </table>
 *
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §5.2, §7.1</a>
 */
public final class DefinitionReasonCodes {

  /** The spec reason code of every requirement-check violation. */
  public static final String INVALID_PROFILE = "INVALID_PROFILE";

  private DefinitionReasonCodes() {}

  /**
   * Returns the spec reason code with which a record is excluded for a problem.
   *
   * @param code the problem's code
   * @return the reason code, e.g. {@code INVALID_VALUE}, or empty for codes without one
   */
  public static Optional<String> forRecord(ViolationCode code) {
    return Objects.requireNonNull(code, "code").specReasonCode();
  }

  /**
   * Returns the spec reason code of a requirement-check violation: always {@code INVALID_PROFILE}.
   *
   * @param code the violation's code
   * @return {@code INVALID_PROFILE}
   */
  public static String forRequirement(ViolationCode code) {
    Objects.requireNonNull(code, "code");
    return INVALID_PROFILE;
  }
}
