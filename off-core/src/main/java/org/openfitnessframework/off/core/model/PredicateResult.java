package org.openfitnessframework.off.core.model;

import java.util.Optional;

/**
 * The predicate result of an accepted trace entry in a fitness decision (OFF 0.3 §11).
 *
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §11</a>
 */
public enum PredicateResult {
  /** {@code PASS}: the record satisfies the condition. */
  PASS("PASS"),
  /** {@code FAIL}: the record violates the condition. */
  FAIL("FAIL");

  private final String specName;

  PredicateResult(String specName) {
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
  public static Optional<PredicateResult> fromSpecName(String specName) {
    for (PredicateResult value : values()) {
      if (value.specName.equals(specName)) {
        return Optional.of(value);
      }
    }
    return Optional.empty();
  }
}
