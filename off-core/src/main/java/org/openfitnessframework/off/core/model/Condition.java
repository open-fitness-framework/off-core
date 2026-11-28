package org.openfitnessframework.off.core.model;

import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.json.JsonConvertible;
import org.openfitnessframework.off.core.json.JsonObject;
import org.openfitnessframework.off.core.json.JsonValue;
import org.openfitnessframework.off.core.model.internal.ArtifactWriter;
import org.openfitnessframework.off.core.model.internal.ProfileReader;
import org.openfitnessframework.off.core.model.internal.ReportReader;
import org.openfitnessframework.off.core.value.ComparisonOperator;
import org.openfitnessframework.off.core.value.TypedValue;

/**
 * The condition of a requirement (OFF 0.3 §5.2): {@code operator} and {@code expected}.
 *
 * <p>Violation codes of {@link #read} and {@link #of}: {@code WRONG_JSON_TYPE}, {@code
 * MISSING_MEMBER}, {@code UNKNOWN_MEMBER}, {@code INVALID_ENUM_VALUE}, {@code
 * OPERATOR_NOT_ALLOWED}, and the typed value codes of PROJ-3.
 *
 * @param operator the operator, allowed for the expected type
 * @param expected the expected typed value
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §5.2</a>
 */
public record Condition(ComparisonOperator operator, TypedValue expected)
    implements JsonConvertible {

  /**
   * Creates the object; prefer {@link #of}, which returns violations instead.
   *
   * @throws IllegalArgumentException if the components break a rule of §5.2
   */
  public Condition {
    Objects.requireNonNull(operator, "operator");
    Objects.requireNonNull(expected, "expected");
    ReportReader.require(
        ArtifactWriter.condition(operator, expected), ProfileReader::readCondition, "Condition");
  }

  /**
   * Builds the object with the checks of reading.
   *
   * @param operator the operator ({@code null} = absent)
   * @param expected the expected ({@code null} = absent)
   * @return the object or the violations
   */
  public static Validation<Condition> of(
      @Nullable ComparisonOperator operator, @Nullable TypedValue expected) {
    return read(ArtifactWriter.condition(operator, expected));
  }

  /**
   * Reads the JSON form; pointers are relative to it.
   *
   * @param json the JSON value
   * @return the model object or all violations
   */
  public static Validation<Condition> read(JsonValue json) {
    return ReportReader.read(json, ProfileReader::readCondition);
  }

  /**
   * Converts this object to a JSON tree.
   *
   * @return the JSON object
   */
  @Override
  public JsonObject toJson() {
    return ArtifactWriter.condition(operator, expected);
  }
}
