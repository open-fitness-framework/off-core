package org.openfitnessframework.off.core.json;

import java.math.BigDecimal;
import java.util.Objects;

/**
 * A JSON number with its exact original text ({@code 5}, {@code 5.0} and {@code 5e0} stay
 * different).
 *
 * @param text the number literal as it appears in the document
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §4.1</a>
 */
public record JsonNumber(String text) implements JsonValue {

  /**
   * Creates a number.
   *
   * @throws IllegalArgumentException if the text is not a JSON number literal (RFC 8259 §6)
   */
  public JsonNumber {
    Objects.requireNonNull(text, "text");
    if (!isLiteral(text)) {
      throw new IllegalArgumentException("not a JSON number: " + text);
    }
  }

  /**
   * Returns the exact value of the number.
   *
   * @return the value as {@code BigDecimal}
   * @throws NumberFormatException if the exponent is outside the range of {@code BigDecimal} (e.g.
   *     {@code 1e9999999999}); such literals are valid JSON and kept as text
   */
  public BigDecimal bigDecimalValue() {
    return new BigDecimal(text);
  }

  /**
   * Tells whether the text is a plain integer literal ({@code 0}, {@code 5}, {@code -12}): no
   * fraction, no exponent, and not {@code -0}.
   *
   * @return {@code true} for plain integer notation
   */
  public boolean isPlainInteger() {
    int i = text.charAt(0) == '-' ? 1 : 0;
    if (text.equals("-0")) {
      return false;
    }
    for (; i < text.length(); i++) {
      if (!isDigit(text.charAt(i))) {
        return false;
      }
    }
    return true;
  }

  /**
   * Tells whether the text is a {@link #isPlainInteger() plain integer} within −9007199254740991 …
   * 9007199254740991 (±(2^53 − 1)).
   *
   * @return {@code true} for a plain integer in that range
   */
  public boolean isSafeInteger() {
    if (!isPlainInteger()) {
      return false;
    }
    int digits = text.charAt(0) == '-' ? text.length() - 1 : text.length();
    // 16 digits always fit into a long
    return digits <= 16 && Math.abs(Long.parseLong(text)) <= JsonNumbers.MAX_SAFE_INTEGER;
  }

  @Override
  public String jsonType() {
    return "number";
  }

  private static boolean isLiteral(String s) {
    int i = 0;
    int n = s.length();
    if (i < n && s.charAt(i) == '-') {
      i++;
    }
    if (i >= n) {
      return false;
    }
    if (s.charAt(i) == '0') {
      i++;
    } else if (isDigit(s.charAt(i))) {
      while (i < n && isDigit(s.charAt(i))) {
        i++;
      }
    } else {
      return false;
    }
    if (i < n && s.charAt(i) == '.') {
      i++;
      int start = i;
      while (i < n && isDigit(s.charAt(i))) {
        i++;
      }
      if (i == start) {
        return false;
      }
    }
    if (i < n && (s.charAt(i) == 'e' || s.charAt(i) == 'E')) {
      i++;
      if (i < n && (s.charAt(i) == '+' || s.charAt(i) == '-')) {
        i++;
      }
      int start = i;
      while (i < n && isDigit(s.charAt(i))) {
        i++;
      }
      if (i == start) {
        return false;
      }
    }
    return i == n;
  }

  private static boolean isDigit(char c) {
    return c >= '0' && c <= '9';
  }
}
