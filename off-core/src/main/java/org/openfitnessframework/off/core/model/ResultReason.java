package org.openfitnessframework.off.core.model;

import java.util.Optional;

/**
 * The reason of an {@code earl:cantTell} test result (OFF 0.3 §6.3).
 *
 * <p>Interim behaviour until <a
 * href="https://github.com/open-fitness-framework/off-specification/issues/11">off-specification#11</a>
 * is decided: only these two values are allowed, and only with {@code earl:cantTell}.
 *
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §6.3</a>
 */
public enum ResultReason {
  /** {@code EXECUTION_ERROR}: The test could not be executed (for example a crash). */
  EXECUTION_ERROR("EXECUTION_ERROR"),
  /** {@code INCONCLUSIVE}: The test ran but gave no decisive result. */
  INCONCLUSIVE("INCONCLUSIVE");

  private final String specName;

  ResultReason(String specName) {
    this.specName = specName;
  }

  /**
   * Returns the exact string used in JSON.
   *
   * @return the specification name
   */
  public String specName() {
    return specName;
  }

  /**
   * Finds the constant for a JSON string (exact, case-sensitive).
   *
   * @param specName the string from JSON
   * @return the constant, or empty if the string is not one of the specified values
   */
  public static Optional<ResultReason> fromSpecName(String specName) {
    for (ResultReason value : values()) {
      if (value.specName.equals(specName)) {
        return Optional.of(value);
      }
    }
    return Optional.empty();
  }
}
