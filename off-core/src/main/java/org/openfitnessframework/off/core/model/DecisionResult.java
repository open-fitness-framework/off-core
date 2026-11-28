package org.openfitnessframework.off.core.model;

import java.util.Optional;

/**
 * The result of a completed evaluation (OFF 0.3 §11). An evaluation error has no result ({@code
 * null} in JSON).
 *
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §11</a>
 */
public enum DecisionResult {
  /** {@code FIT}: every requirement passed. */
  FIT("FIT"),
  /** {@code NOT_FIT}: at least one requirement failed. */
  NOT_FIT("NOT_FIT"),
  /** {@code NOT_ASSESSABLE}: no requirement failed, but not all passed. */
  NOT_ASSESSABLE("NOT_ASSESSABLE");

  private final String specName;

  DecisionResult(String specName) {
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
  public static Optional<DecisionResult> fromSpecName(String specName) {
    for (DecisionResult value : values()) {
      if (value.specName.equals(specName)) {
        return Optional.of(value);
      }
    }
    return Optional.empty();
  }
}
