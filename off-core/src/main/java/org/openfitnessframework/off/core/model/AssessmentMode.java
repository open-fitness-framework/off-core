package org.openfitnessframework.off.core.model;

import java.util.Optional;

/**
 * The EARL mode of an assessment (OFF 0.3 §6.2).
 *
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §6.2</a>
 */
public enum AssessmentMode {
  /** {@code earl:automatic}: Carried out by tools without human intervention. */
  AUTOMATIC("earl:automatic"),
  /** {@code earl:manual}: Carried out by people. */
  MANUAL("earl:manual"),
  /** {@code earl:semiAuto}: Carried out by tools with human intervention. */
  SEMI_AUTO("earl:semiAuto"),
  /** {@code earl:undisclosed}: The mode is not disclosed. */
  UNDISCLOSED("earl:undisclosed"),
  /** {@code earl:unknownMode}: The mode is unknown. */
  UNKNOWN_MODE("earl:unknownMode");

  private final String specName;

  AssessmentMode(String specName) {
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
  public static Optional<AssessmentMode> fromSpecName(String specName) {
    for (AssessmentMode value : values()) {
      if (value.specName.equals(specName)) {
        return Optional.of(value);
      }
    }
    return Optional.empty();
  }
}
