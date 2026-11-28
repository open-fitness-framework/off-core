package org.openfitnessframework.off.core.model;

import java.util.Optional;

/**
 * The evaluation status of a fitness decision (OFF 0.3 §11).
 *
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §11</a>
 */
public enum EvaluationStatus {
  /** {@code completed}: the evaluation ran; {@code result} is set and {@code errors} is empty. */
  COMPLETED("completed"),
  /**
   * {@code error}: the evaluation failed; {@code result} is {@code null} and there is at least one
   * error.
   */
  ERROR("error");

  private final String specName;

  EvaluationStatus(String specName) {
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
  public static Optional<EvaluationStatus> fromSpecName(String specName) {
    for (EvaluationStatus value : values()) {
      if (value.specName.equals(specName)) {
        return Optional.of(value);
      }
    }
    return Optional.empty();
  }
}
