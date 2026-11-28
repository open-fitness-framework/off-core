package org.openfitnessframework.off.core.model;

import java.util.Optional;

/**
 * The evidence access level of evidence constraints (OFF 0.3 §5.3). The core knows only {@code
 * summary}; {@code retrievable} belongs to extension E2, which off-core does not support.
 *
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §5.3</a>
 */
public enum EvidenceAccess {
  /** {@code summary}: supplementary evidence need not be retrievable. */
  SUMMARY("summary");

  private final String specName;

  EvidenceAccess(String specName) {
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
  public static Optional<EvidenceAccess> fromSpecName(String specName) {
    for (EvidenceAccess value : values()) {
      if (value.specName.equals(specName)) {
        return Optional.of(value);
      }
    }
    return Optional.empty();
  }
}
