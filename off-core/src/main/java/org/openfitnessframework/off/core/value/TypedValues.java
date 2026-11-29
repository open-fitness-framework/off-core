package org.openfitnessframework.off.core.value;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.Violation;
import org.openfitnessframework.off.core.ViolationCode;
import org.openfitnessframework.off.core.json.JsonBoolean;
import org.openfitnessframework.off.core.json.JsonObject;
import org.openfitnessframework.off.core.json.JsonPointer;
import org.openfitnessframework.off.core.json.JsonString;
import org.openfitnessframework.off.core.json.JsonValue;

/**
 * Parses and compares typed values (OFF 0.3 §4.2).
 *
 * <p>A typed value object has exactly the members {@code type}, {@code value} and, for {@code
 * decimal} and {@code integer} only, {@code unit}. Comparisons are exact ({@code BigDecimal} /
 * {@code BigInteger}, no rounding, no tolerance) and never coerce: a type or unit mismatch or a
 * disallowed operator is an error, never {@code false}.
 *
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §4.2</a>
 */
public final class TypedValues {

  private static final Pattern DECIMAL = Pattern.compile("-?(0|[1-9][0-9]*)(\\.[0-9]+)?");
  private static final Pattern NEGATIVE_ZERO = Pattern.compile("-0(\\.0+)?");
  private static final Pattern INTEGER = Pattern.compile("0|-?[1-9][0-9]*");

  private TypedValues() {}

  /**
   * Parses a typed value object.
   *
   * <p>Violation codes, in member order:
   *
   * <ul>
   *   <li>{@code INVALID_TYPED_VALUE}: not an object, missing {@code type} or {@code value},
   *       unknown {@code type}, {@code unit} missing for {@code decimal}/{@code integer} or present
   *       for other types, any other member, {@code value} or {@code unit} of the wrong JSON type
   *   <li>{@code INVALID_DECIMAL}: {@code decimal} value not {@code -?(0|[1-9][0-9]*)(\.[0-9]+)?}
   *       or negative zero
   *   <li>{@code INVALID_INTEGER_STRING}: {@code integer} value not {@code 0|-?[1-9][0-9]*}
   *   <li>{@code INVALID_URI}: {@code unit} or {@code iri} value not an absolute URI
   * </ul>
   *
   * @param node the JSON value
   * @param pointer JSON Pointer of the typed value object
   * @return the typed value, or all violations
   */
  public static Validation<TypedValue> parse(JsonValue node, String pointer) {
    if (!(node instanceof JsonObject object)) {
      return Validation.invalid(
          invalid(pointer, "typed value must be an object, found " + node.jsonType()));
    }
    List<Violation> violations = new ArrayList<>();
    JsonValue typeNode = object.members().get("type");
    ValueType type = null;
    if (typeNode == null) {
      violations.add(invalid(pointer, "missing member type"));
    } else if (typeNode instanceof JsonString s) {
      type = ValueType.fromSpecName(s.value()).orElse(null);
    }
    if (!object.members().containsKey("value")) {
      violations.add(invalid(pointer, "missing member value"));
    }
    if (type != null && type.isNumeric() && !object.members().containsKey("unit")) {
      violations.add(invalid(pointer, "missing member unit, required for " + type.specName()));
    }
    String value = null;
    String unit = null;
    for (Map.Entry<String, JsonValue> member : object.members().entrySet()) {
      String memberPointer = JsonPointer.append(pointer, member.getKey());
      JsonValue memberValue = member.getValue();
      switch (member.getKey()) {
        case "type" -> {
          if (type == null) {
            violations.add(
                invalid(
                    memberPointer,
                    "type must be one of boolean, decimal, integer, string, iri, found "
                        + describe(memberValue)));
          }
        }
        case "value" -> {
          if (type != null) {
            Violation problem = checkValue(type, memberValue, memberPointer);
            if (problem == null) {
              value = valueText(memberValue);
            } else {
              violations.add(problem);
            }
          }
        }
        case "unit" -> {
          if (type != null && !type.isNumeric()) {
            violations.add(
                invalid(memberPointer, "unit is not allowed for type " + type.specName()));
          } else if (!(memberValue instanceof JsonString s)) {
            violations.add(
                invalid(memberPointer, "unit must be a string, found " + memberValue.jsonType()));
          } else if (!Uris.isAbsolute(s.value())) {
            violations.add(Uris.checkAbsolute(s.value(), memberPointer).violations().get(0));
          } else {
            unit = s.value();
          }
        }
        default -> violations.add(invalid(memberPointer, "unknown member " + member.getKey()));
      }
    }
    if (!violations.isEmpty()) {
      return Validation.invalid(violations);
    }
    return Validation.valid(
        new TypedValue(Objects.requireNonNull(type), Objects.requireNonNull(value), unit));
  }

  /**
   * Compares two typed values; see {@link #compare(TypedValue, ComparisonOperator, TypedValue,
   * String)}. Violations have the pointer {@code ""}.
   *
   * @param left the left operand
   * @param operator the operator
   * @param right the right operand
   * @return the comparison result, or the violations
   */
  public static Validation<Boolean> compare(
      TypedValue left, ComparisonOperator operator, TypedValue right) {
    return compare(left, operator, right, "");
  }

  /**
   * Compares two typed values exactly: {@code left operator right}.
   *
   * <p>{@code decimal} and {@code integer} values are compared by numeric value ({@code "1.50" eq
   * "1.5"}); {@code boolean}, {@code string} and {@code iri} values by exact equality (no
   * normalization).
   *
   * <p>Violation codes (ordered by code): {@code TYPE_MISMATCH} (different types, for every
   * operator including {@code ne}), {@code OPERATOR_NOT_ALLOWED} (operator not allowed for the
   * type), {@code UNIT_MISMATCH} (same numeric type, different unit strings).
   *
   * @param left the left operand
   * @param operator the operator
   * @param right the right operand
   * @param pointer JSON Pointer to report violations at (e.g. the requirement)
   * @return the comparison result, or the violations
   */
  public static Validation<Boolean> compare(
      TypedValue left, ComparisonOperator operator, TypedValue right, String pointer) {
    List<Violation> violations = new ArrayList<>();
    if (left.type() != right.type()) {
      violations.add(
          new Violation(
              ViolationCode.TYPE_MISMATCH,
              pointer,
              "cannot compare " + left.type().specName() + " with " + right.type().specName()));
    }
    if (!left.type().allows(operator) || !right.type().allows(operator)) {
      ValueType type = left.type().allows(operator) ? right.type() : left.type();
      violations.add(
          new Violation(
              ViolationCode.OPERATOR_NOT_ALLOWED,
              pointer,
              "operator " + operator.specName() + " is not allowed for " + type.specName()));
    }
    if (violations.isEmpty() && !Objects.equals(left.unit(), right.unit())) {
      violations.add(
          new Violation(
              ViolationCode.UNIT_MISMATCH,
              pointer,
              "cannot compare unit " + left.unit() + " with unit " + right.unit()));
    }
    if (!violations.isEmpty()) {
      violations.sort(Violation.BY_CODE);
      return Validation.invalid(violations);
    }
    int comparison =
        left.type().isNumeric()
            ? compareDecimalStrings(left.value(), right.value())
            : left.value().equals(right.value()) ? 0 : 1;
    return Validation.valid(operator.test(comparison));
  }

  /**
   * Compares two valid decimal or integer strings exactly, in linear time (parsing very long
   * strings into {@code BigDecimal} would take quadratic time). Same result as {@code
   * BigDecimal.compareTo}.
   */
  static int compareDecimalStrings(String a, String b) {
    boolean negativeA = a.charAt(0) == '-';
    boolean negativeB = b.charAt(0) == '-';
    if (negativeA != negativeB) {
      // negative zero is not a valid value, so a negative value is always below a non-negative one
      return negativeA ? -1 : 1;
    }
    int magnitude =
        compareMagnitudes(a.substring(negativeA ? 1 : 0), b.substring(negativeB ? 1 : 0));
    return negativeA ? -magnitude : magnitude;
  }

  private static int compareMagnitudes(String a, String b) {
    int dotA = a.indexOf('.');
    int dotB = b.indexOf('.');
    String intA = dotA < 0 ? a : a.substring(0, dotA);
    String intB = dotB < 0 ? b : b.substring(0, dotB);
    // integer parts have no leading zeros, so the longer one is larger
    if (intA.length() != intB.length()) {
      return intA.length() < intB.length() ? -1 : 1;
    }
    int result = intA.compareTo(intB);
    if (result != 0) {
      return Integer.signum(result);
    }
    String fracA = dotA < 0 ? "" : a.substring(dotA + 1);
    String fracB = dotB < 0 ? "" : b.substring(dotB + 1);
    int length = Math.max(fracA.length(), fracB.length());
    for (int i = 0; i < length; i++) {
      char digitA = i < fracA.length() ? fracA.charAt(i) : '0';
      char digitB = i < fracB.length() ? fracB.charAt(i) : '0';
      if (digitA != digitB) {
        return digitA < digitB ? -1 : 1;
      }
    }
    return 0;
  }

  /**
   * Compares two numeric value strings exactly (OFF 0.3 §4.2), for example the bounds of a
   * definition's {@code range}. Integer strings are decimal strings, so both may be mixed.
   *
   * @param left a decimal or integer string
   * @param right a decimal or integer string
   * @return a negative number, zero or a positive number as {@code left} is below, equal to or
   *     above {@code right} (same result as {@code BigDecimal.compareTo})
   * @throws IllegalArgumentException if a string is not a decimal string
   */
  public static int compareNumericValues(String left, String right) {
    for (String value : List.of(left, right)) {
      if (!isDecimal(value)) {
        throw new IllegalArgumentException("not a decimal string: " + value);
      }
    }
    return compareDecimalStrings(left, right);
  }

  /**
   * Tells whether a value string is valid for the type (OFF 0.3 §4.2), for example a bound of a
   * definition's {@code range}: the decimal or integer grammar, {@code true}/{@code false} for
   * {@code boolean}, an absolute URI for {@code iri}, any string for {@code string}.
   *
   * @param type the value type
   * @param value the value string
   * @return {@code true} if the string is a valid value of the type
   */
  public static boolean isValidValue(ValueType type, String value) {
    return switch (type) {
      case BOOLEAN -> value.equals("true") || value.equals("false");
      case DECIMAL -> isDecimal(value);
      case INTEGER -> INTEGER.matcher(value).matches();
      case STRING -> true;
      // §4.2: iri values are absolute ASCII URIs, decided in off-specification#8:
      // https://github.com/open-fitness-framework/off-specification/issues/8
      case IRI -> Uris.isAbsolute(value);
    };
  }

  private static boolean isDecimal(String value) {
    return DECIMAL.matcher(value).matches() && !NEGATIVE_ZERO.matcher(value).matches();
  }

  private static @Nullable Violation checkValue(ValueType type, JsonValue value, String pointer) {
    if (type == ValueType.BOOLEAN) {
      return value instanceof JsonBoolean
          ? null
          : invalid(pointer, "value of a boolean must be true or false, found " + value.jsonType());
    }
    if (!(value instanceof JsonString s)) {
      return invalid(
          pointer,
          "value of a " + type.specName() + " must be a string, found " + value.jsonType());
    }
    if (isValidValue(type, s.value())) {
      return null;
    }
    String text = "\"" + s.value() + "\"";
    return switch (type) {
      case DECIMAL ->
          new Violation(
              ViolationCode.INVALID_DECIMAL,
              pointer,
              text + " is not a decimal (-?(0|[1-9][0-9]*)(.[0-9]+)?, no negative zero)");
      case INTEGER ->
          new Violation(
              ViolationCode.INVALID_INTEGER_STRING,
              pointer,
              text + " is not an integer string (0|-?[1-9][0-9]*)");
      default ->
          new Violation(ViolationCode.INVALID_URI, pointer, text + " is not an absolute URI");
    };
  }

  private static String valueText(JsonValue value) {
    return value instanceof JsonBoolean b
        ? String.valueOf(b.value())
        : ((JsonString) value).value();
  }

  private static String describe(JsonValue value) {
    return value instanceof JsonString s ? "\"" + s.value() + "\"" : value.jsonType();
  }

  private static Violation invalid(String pointer, String message) {
    return new Violation(ViolationCode.INVALID_TYPED_VALUE, pointer, message);
  }
}
