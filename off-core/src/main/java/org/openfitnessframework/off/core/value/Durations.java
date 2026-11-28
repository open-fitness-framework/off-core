package org.openfitnessframework.off.core.value;

import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.Violation;
import org.openfitnessframework.off.core.ViolationCode;
import org.openfitnessframework.off.core.json.JsonNumber;
import org.openfitnessframework.off.core.json.JsonValue;

/**
 * Parses durations (OFF 0.3 §4.2): JSON numbers in plain integer notation from 0 to
 * 9007199254740991.
 *
 * <p>Interim behaviour until <a
 * href="https://github.com/open-fitness-framework/off-specification/issues/9">off-specification#9</a>
 * is decided: only plain integer notation is accepted ({@code 60}); {@code 60.0}, {@code 6e1},
 * {@code -0}, negative values and strings are rejected.
 *
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §4.2</a>
 */
public final class Durations {

  private Durations() {}

  /**
   * Parses a duration.
   *
   * <p>Violation code: {@code INVALID_DURATION}.
   *
   * @param value the JSON value
   * @param pointer JSON Pointer of the value
   * @return the duration value, or the violation
   */
  public static Validation<Long> parse(JsonValue value, String pointer) {
    if (value instanceof JsonNumber number
        && number.isSafeInteger()
        && number.text().charAt(0) != '-') {
      return Validation.valid(Long.parseLong(number.text()));
    }
    String found = value instanceof JsonNumber number ? number.text() : value.jsonType();
    return Validation.invalid(
        new Violation(
            ViolationCode.INVALID_DURATION,
            pointer,
            "duration must be a plain integer from 0 to 9007199254740991, found " + found));
  }
}
