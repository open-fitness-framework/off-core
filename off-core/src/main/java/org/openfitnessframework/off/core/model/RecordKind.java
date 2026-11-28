package org.openfitnessframework.off.core.model;

import java.util.Optional;

/**
 * The kind of an assertion record (OFF 0.3 §6.3).
 *
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §6.3</a>
 */
public enum RecordKind {
  /** {@code test}: An EARL test assertion with a result. */
  TEST("test"),
  /** {@code measurement}: A DQV quality measurement with an execution status. */
  MEASUREMENT("measurement");

  private final String specName;

  RecordKind(String specName) {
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
  public static Optional<RecordKind> fromSpecName(String specName) {
    for (RecordKind value : values()) {
      if (value.specName.equals(specName)) {
        return Optional.of(value);
      }
    }
    return Optional.empty();
  }
}
