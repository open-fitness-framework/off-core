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

/**
 * The {@code range} of a measurement definition (OFF 0.3 §7.1): optional inclusive {@code minimum}
 * and {@code maximum}.
 *
 * <p>Read on its own, the bounds are compared with each other only; the definition's value type and
 * unit are checked by {@link AssertionDefinition}.
 *
 * <p>Violation codes of {@link #read} and {@link #of}: {@code WRONG_JSON_TYPE}, {@code
 * UNKNOWN_MEMBER}, {@code INVALID_RANGE}, {@code DEFINITION_FORM_MISMATCH} (bounds of different
 * types or units), and the typed value codes of PROJ-3.
 *
 * @param minimum the optional inclusive minimum
 * @param maximum the optional inclusive maximum
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §7.1</a>
 */
public record ValueRange(@Nullable TypedValue minimum, @Nullable TypedValue maximum)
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
  public static Validation<ValueRange> of(
      @Nullable TypedValue minimum, @Nullable TypedValue maximum) {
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
   * Converts this object to a JSON tree.
   *
   * @return the JSON object
   */
  @Override
  public JsonObject toJson() {
    return ArtifactWriter.valueRange(minimum, maximum);
  }
}
