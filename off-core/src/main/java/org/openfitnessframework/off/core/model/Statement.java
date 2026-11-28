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

/**
 * The statement of a requirement (OFF 0.3 §5.2): the pinned {@code definition} and its {@code
 * parameters}.
 *
 * <p>Violation codes of {@link #read} and {@link #of}: {@code WRONG_JSON_TYPE}, {@code
 * MISSING_MEMBER}, {@code UNKNOWN_MEMBER}, {@code NOT_AN_INTEGER}, {@code INTEGER_OUT_OF_RANGE},
 * and the codes of {@link ArtifactRef}.
 *
 * @param definition the pinned criterion or metric
 * @param parameters the parameters, a free JSON object with integer-only numbers
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §5.2</a>
 */
public record Statement(ArtifactRef definition, JsonObject parameters) implements JsonConvertible {

  /**
   * Creates the object; prefer {@link #of}, which returns violations instead.
   *
   * @throws IllegalArgumentException if the components break a rule of §5.2
   */
  public Statement {
    Objects.requireNonNull(definition, "definition");
    Objects.requireNonNull(parameters, "parameters");
    ReportReader.require(
        ArtifactWriter.statement(definition, parameters),
        ProfileReader::readStatement,
        "Statement");
  }

  /**
   * Builds the object with the checks of reading.
   *
   * @param definition the definition ({@code null} = absent)
   * @param parameters the parameters ({@code null} = absent)
   * @return the object or the violations
   */
  public static Validation<Statement> of(
      @Nullable ArtifactRef definition, @Nullable JsonObject parameters) {
    return read(ArtifactWriter.statement(definition, parameters));
  }

  /**
   * Reads the JSON form; pointers are relative to it.
   *
   * @param json the JSON value
   * @return the model object or all violations
   */
  public static Validation<Statement> read(JsonValue json) {
    return ReportReader.read(json, ProfileReader::readStatement);
  }

  /**
   * Converts this object to a JSON tree.
   *
   * @return the JSON object
   */
  @Override
  public JsonObject toJson() {
    return ArtifactWriter.statement(definition, parameters);
  }
}
