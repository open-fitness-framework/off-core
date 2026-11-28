package org.openfitnessframework.off.core.model;

import java.util.Optional;

/**
 * The outcome of one requirement in a fitness decision (OFF 0.3 §11).
 *
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §11</a>
 */
public enum RequirementOutcome {
  /** {@code PASS}: the requirement is satisfied. */
  PASS("PASS"),
  /** {@code FAIL}: the requirement is violated. */
  FAIL("FAIL"),
  /** {@code UNKNOWN}: no admissible evidence decides the requirement. */
  UNKNOWN("UNKNOWN"),
  /** {@code CONFLICT}: admissible evidence contradicts itself. */
  CONFLICT("CONFLICT");

  private final String specName;

  RequirementOutcome(String specName) {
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
  public static Optional<RequirementOutcome> fromSpecName(String specName) {
    for (RequirementOutcome value : values()) {
      if (value.specName.equals(specName)) {
        return Optional.of(value);
      }
    }
    return Optional.empty();
  }
}
