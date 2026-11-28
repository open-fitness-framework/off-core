package org.openfitnessframework.off.core.model;

import java.util.Optional;

/**
 * The role of an evidence item (OFF 0.3 §6.4).
 *
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §6.4</a>
 */
public enum EvidenceRole {
  /** {@code log}: A log of the assessment. */
  LOG("log"),
  /** {@code result}: A result file. */
  RESULT("result"),
  /** {@code reference}: Reference data. */
  REFERENCE("reference"),
  /** {@code method}: A method description. */
  METHOD("method"),
  /** {@code other}: Any other evidence. */
  OTHER("other");

  private final String specName;

  EvidenceRole(String specName) {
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
  public static Optional<EvidenceRole> fromSpecName(String specName) {
    for (EvidenceRole value : values()) {
      if (value.specName.equals(specName)) {
        return Optional.of(value);
      }
    }
    return Optional.empty();
  }
}
