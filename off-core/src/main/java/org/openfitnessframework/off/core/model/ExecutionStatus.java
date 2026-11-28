package org.openfitnessframework.off.core.model;

import java.util.Optional;

/**
 * The execution status of a measurement record (OFF 0.3 §6.3).
 *
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §6.3</a>
 */
public enum ExecutionStatus {
  /** {@code completed}: The measurement completed and has a value. */
  COMPLETED("completed"),
  /** {@code error}: The measurement failed with an error. */
  ERROR("error"),
  /** {@code inconclusive}: The measurement gave no decisive value. */
  INCONCLUSIVE("inconclusive"),
  /** {@code notExecuted}: The measurement was not executed. */
  NOT_EXECUTED("notExecuted"),
  /** {@code inapplicable}: The measurement does not apply. */
  INAPPLICABLE("inapplicable");

  private final String specName;

  ExecutionStatus(String specName) {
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
  public static Optional<ExecutionStatus> fromSpecName(String specName) {
    for (ExecutionStatus value : values()) {
      if (value.specName.equals(specName)) {
        return Optional.of(value);
      }
    }
    return Optional.empty();
  }
}
