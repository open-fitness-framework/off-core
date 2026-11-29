package org.openfitnessframework.off.core.model;

import org.jspecify.annotations.Nullable;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.json.JsonConvertible;
import org.openfitnessframework.off.core.json.JsonObject;
import org.openfitnessframework.off.core.json.JsonValue;
import org.openfitnessframework.off.core.model.internal.ArtifactWriter;
import org.openfitnessframework.off.core.model.internal.DefinitionReader;
import org.openfitnessframework.off.core.model.internal.ReportReader;
import org.openfitnessframework.off.core.value.TypedValue;
import org.openfitnessframework.off.core.value.ValueType;

/**
 * The {@code range} of a measurement definition (OFF 0.3 §7.1): optional inclusive {@code minimum}
 * and {@code maximum}, each a string in the representation of the definition's {@code valueType}
 * (§4.2), for example {@code {"minimum": "0", "maximum": "1"}}. The unit is the definition's {@code
 * unit}.
 *
 * <p>Read on its own, each bound must be a decimal string (integer strings are decimal strings) and
 * the bounds are compared with each other; the grammar of the definition's value type is checked by
 * {@link AssertionDefinition}. Use {@link #minimum(ValueType, String)} and {@link
 * #maximum(ValueType, String)} to get the bounds as typed values.
 *
 * <p>Violation codes of {@link #read} and {@link #of}: {@code WRONG_JSON_TYPE} (a bound that is not
 * a string, e.g. a typed value object), {@code UNKNOWN_MEMBER}, {@code INVALID_DECIMAL}, {@code
 * INVALID_RANGE}.
 *
 * @param minimum the optional inclusive minimum, a decimal or integer string
 * @param maximum the optional inclusive maximum, a decimal or integer string
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §7.1</a>
 */
public record ValueRange(@Nullable String minimum, @Nullable String maximum)
    implements JsonConvertible {

  /**
   * Creates the object; prefer {@link #of}, which returns violations instead.
   *
   * @throws IllegalArgumentException if the components break a rule of §7.1
   */
  public ValueRange {
    ReportReader.require(
        ArtifactWriter.valueRange(minimum, maximum), DefinitionReader::readRange, "ValueRange");
  }

  /**
   * Builds the object with the checks of reading.
   *
   * @param minimum the minimum ({@code null} = absent)
   * @param maximum the maximum ({@code null} = absent)
   * @return the object or the violations
   */
  public static Validation<ValueRange> of(@Nullable String minimum, @Nullable String maximum) {
    return read(ArtifactWriter.valueRange(minimum, maximum));
  }

  /**
   * Reads the JSON form; pointers are relative to it.
   *
   * @param json the JSON value
   * @return the model object or all violations
   */
  public static Validation<ValueRange> read(JsonValue json) {
    return ReportReader.read(json, DefinitionReader::readRange);
  }

  /**
   * Returns the minimum as a typed value of a definition.
   *
   * @param valueType the definition's numeric value type
   * @param unit the definition's unit
   * @return the typed value, or {@code null} if the minimum is absent
   * @throws IllegalArgumentException if the minimum does not fit the value type or the unit is not
   *     an absolute URI
   */
  public @Nullable TypedValue minimum(ValueType valueType, String unit) {
    return minimum == null ? null : new TypedValue(valueType, minimum, unit);
  }

  /**
   * Returns the maximum as a typed value of a definition.
   *
   * @param valueType the definition's numeric value type
   * @param unit the definition's unit
   * @return the typed value, or {@code null} if the maximum is absent
   * @throws IllegalArgumentException if the maximum does not fit the value type or the unit is not
   *     an absolute URI
   */
  public @Nullable TypedValue maximum(ValueType valueType, String unit) {
    return maximum == null ? null : new TypedValue(valueType, maximum, unit);
  }

  /**
   * Converts this object to a JSON tree.
   *
   * @return the JSON object
   */
  @Override
  public JsonObject toJson() {
    return ArtifactWriter.valueRange(minimum, maximum);
  }
}
