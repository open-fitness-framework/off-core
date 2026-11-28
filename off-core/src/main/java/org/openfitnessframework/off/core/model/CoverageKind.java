package org.openfitnessframework.off.core.model;

import java.util.Optional;

/**
 * The kind of a coverage (OFF 0.3 §4.5). The core knows only {@code complete}; {@code sampled}
 * belongs to extension E1, which off-core does not support.
 *
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §4.5</a>
 */
public enum CoverageKind {
  /** {@code complete}: All data within the scope was examined. */
  COMPLETE("complete");

  private final String specName;

  CoverageKind(String specName) {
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
  public static Optional<CoverageKind> fromSpecName(String specName) {
    for (CoverageKind value : values()) {
      if (value.specName.equals(specName)) {
        return Optional.of(value);
      }
    }
    return Optional.empty();
  }
}
