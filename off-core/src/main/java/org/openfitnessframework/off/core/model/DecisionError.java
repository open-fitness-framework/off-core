package org.openfitnessframework.off.core.model;

import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.json.JsonConvertible;
import org.openfitnessframework.off.core.json.JsonObject;
import org.openfitnessframework.off.core.json.JsonValue;
import org.openfitnessframework.off.core.model.internal.ArtifactWriter;
import org.openfitnessframework.off.core.model.internal.DecisionReader;
import org.openfitnessframework.off.core.model.internal.ReportReader;

/**
 * An entry of a decision's {@code errors} (OFF 0.3 §11): exactly {@code code} and {@code message}.
 *
 * <p>Violation codes of {@link #read} and {@link #of}: {@code WRONG_JSON_TYPE}, {@code
 * MISSING_MEMBER}, {@code UNKNOWN_MEMBER}, {@code INVALID_REASON_CODE}.
 *
 * @param code the machine-readable reason code
 * @param message the human-readable message
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §11</a>
 */
public record DecisionError(String code, String message) implements JsonConvertible {

  /**
   * Creates the object; prefer {@link #of}, which returns violations instead.
   *
   * @throws IllegalArgumentException if the components break a rule of §11
   */
  public DecisionError {
    Objects.requireNonNull(code, "code");
    Objects.requireNonNull(message, "message");
    ReportReader.require(
        ArtifactWriter.decisionError(code, message), DecisionReader::readError, "DecisionError");
  }

  /**
   * Builds the object with the checks of reading.
   *
   * @param code the code ({@code null} = absent)
   * @param message the message ({@code null} = absent)
   * @return the object or the violations
   */
  public static Validation<DecisionError> of(@Nullable String code, @Nullable String message) {
    return read(ArtifactWriter.decisionError(code, message));
  }

  /**
   * Reads the JSON form; pointers are relative to it.
   *
   * @param json the JSON value
   * @return the model object or all violations
   */
  public static Validation<DecisionError> read(JsonValue json) {
    return ReportReader.read(json, DecisionReader::readError);
  }

  /**
   * Converts this object to a JSON tree.
   *
   * @return the JSON object
   */
  @Override
  public JsonObject toJson() {
    return ArtifactWriter.decisionError(code, message);
  }
}
