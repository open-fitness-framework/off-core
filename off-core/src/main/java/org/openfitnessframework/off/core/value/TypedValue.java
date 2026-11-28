package org.openfitnessframework.off.core.value;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * A typed value (OFF 0.3 §4.2) with its original {@code value} string.
 *
 * <p>Create typed values from JSON with {@link TypedValues#parse}; the constructor is for producers
 * and rejects invalid values with an exception.
 *
 * @param type the value type
 * @param value the original value: {@code true}/{@code false} for {@code boolean}, otherwise the
 *     exact JSON string (e.g. {@code "1.50"} stays {@code "1.50"})
 * @param unit the unit (absolute URI) for {@code decimal} and {@code integer}, otherwise {@code
 *     null}
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §4.2</a>
 */
public record TypedValue(ValueType type, String value, @Nullable String unit) {

  /**
   * Creates a typed value.
   *
   * @throws IllegalArgumentException if the value does not fit the type, or the unit is missing,
   *     superfluous or not an absolute URI
   */
  public TypedValue {
    Objects.requireNonNull(type, "type");
    Objects.requireNonNull(value, "value");
    if (type.isNumeric() != (unit != null)) {
      throw new IllegalArgumentException(
          "unit is " + (unit == null ? "required" : "not allowed") + " for " + type.specName());
    }
    if (unit != null && !Uris.isAbsolute(unit)) {
      throw new IllegalArgumentException("unit is not an absolute URI: " + unit);
    }
    if (!TypedValues.isValidValue(type, value)) {
      throw new IllegalArgumentException("invalid " + type.specName() + " value: " + value);
    }
  }

  /**
   * Returns the value of a {@code boolean}.
   *
   * @return the boolean
   * @throws IllegalStateException if the type is not {@code boolean}
   */
  public boolean booleanValue() {
    requireType(ValueType.BOOLEAN);
    return value.equals("true");
  }

  /**
   * Returns the exact value of a {@code decimal}.
   *
   * <p>Converting very long values takes time; {@link TypedValues#compare} compares without
   * converting.
   *
   * @return the decimal
   * @throws IllegalStateException if the type is not {@code decimal}
   */
  public BigDecimal decimalValue() {
    requireType(ValueType.DECIMAL);
    return new BigDecimal(value);
  }

  /**
   * Returns the value of an {@code integer}.
   *
   * <p>Converting very long values takes time; {@link TypedValues#compare} compares without
   * converting.
   *
   * @return the integer
   * @throws IllegalStateException if the type is not {@code integer}
   */
  public BigInteger integerValue() {
    requireType(ValueType.INTEGER);
    return new BigInteger(value);
  }

  private void requireType(ValueType expected) {
    if (type != expected) {
      throw new IllegalStateException(
          "typed value is " + type.specName() + ", not " + expected.specName());
    }
  }
}
