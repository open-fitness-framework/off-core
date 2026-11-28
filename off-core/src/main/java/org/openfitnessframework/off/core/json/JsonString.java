package org.openfitnessframework.off.core.json;

import java.util.Objects;

/**
 * A JSON string with its exact code points (no Unicode normalization).
 *
 * @param value the string value; never contains a lone surrogate
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §4.1</a>
 */
public record JsonString(String value) implements JsonValue {

  /**
   * Creates a string value.
   *
   * @throws IllegalArgumentException if the value contains a lone surrogate
   */
  public JsonString {
    checked(value);
  }

  @Override
  public String jsonType() {
    return "string";
  }

  /** Returns the string if it holds only complete surrogate pairs, else throws. */
  static String checked(String value) {
    Objects.requireNonNull(value, "value");
    for (int i = 0; i < value.length(); i++) {
      char c = value.charAt(i);
      if (Character.isHighSurrogate(c)
          && i + 1 < value.length()
          && Character.isLowSurrogate(value.charAt(i + 1))) {
        i++;
      } else if (Character.isSurrogate(c)) {
        throw new IllegalArgumentException("lone surrogate at index " + i);
      }
    }
    return value;
  }
}
