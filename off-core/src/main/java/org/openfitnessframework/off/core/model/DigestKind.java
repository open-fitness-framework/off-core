package org.openfitnessframework.off.core.model;

import java.util.Optional;

/**
 * What an asset binding digest covers (OFF 0.3 §4.4).
 *
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §4.4</a>
 */
public enum DigestKind {
  /** {@code content}: The digest covers one content object. */
  CONTENT("content"),
  /** {@code manifest}: The digest covers a manifest of a collection or snapshot. */
  MANIFEST("manifest");

  private final String specName;

  DigestKind(String specName) {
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
  public static Optional<DigestKind> fromSpecName(String specName) {
    for (DigestKind value : values()) {
      if (value.specName.equals(specName)) {
        return Optional.of(value);
      }
    }
    return Optional.empty();
  }
}
