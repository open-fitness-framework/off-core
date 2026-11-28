package org.openfitnessframework.off.core.model;

import java.util.Optional;

/**
 * The EARL outcome of a test result (OFF 0.3 §6.3).
 *
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §6.3</a>
 */
public enum Outcome {
  /** {@code earl:passed}: The criterion is satisfied. */
  PASSED("earl:passed"),
  /** {@code earl:failed}: The criterion is not satisfied. */
  FAILED("earl:failed"),
  /** {@code earl:cantTell}: It could not be decided whether the criterion is satisfied. */
  CANT_TELL("earl:cantTell"),
  /** {@code earl:inapplicable}: The criterion does not apply. */
  INAPPLICABLE("earl:inapplicable"),
  /** {@code earl:untested}: The criterion was not tested. */
  UNTESTED("earl:untested");

  private final String specName;

  Outcome(String specName) {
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
  public static Optional<Outcome> fromSpecName(String specName) {
    for (Outcome value : values()) {
      if (value.specName.equals(specName)) {
        return Optional.of(value);
      }
    }
    return Optional.empty();
  }
}
