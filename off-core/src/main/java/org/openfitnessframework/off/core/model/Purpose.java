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
 * The purpose of a fitness profile (OFF 0.3 §5.1): exactly {@code id} and {@code description}.
 *
 * <p>Violation codes of {@link #read} and {@link #of}: {@code WRONG_JSON_TYPE}, {@code
 * MISSING_MEMBER}, {@code UNKNOWN_MEMBER}, {@code INVALID_URI}.
 *
 * @param id the purpose identity, an absolute URI
 * @param description the human-readable description
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §5.1</a>
 */
public record Purpose(String id, String description) implements JsonConvertible {

  /**
   * Creates the object; prefer {@link #of}, which returns violations instead.
   *
   * @throws IllegalArgumentException if the components break a rule of §5.1
   */
  public Purpose {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(description, "description");
    ReportReader.require(
        ArtifactWriter.purpose(id, description), ProfileReader::readPurpose, "Purpose");
  }

  /**
   * Builds the object with the checks of reading.
   *
   * @param id the id ({@code null} = absent)
   * @param description the description ({@code null} = absent)
   * @return the object or the violations
   */
  public static Validation<Purpose> of(@Nullable String id, @Nullable String description) {
    return read(ArtifactWriter.purpose(id, description));
  }

  /**
   * Reads the JSON form; pointers are relative to it.
   *
   * @param json the JSON value
   * @return the model object or all violations
   */
  public static Validation<Purpose> read(JsonValue json) {
    return ReportReader.read(json, ProfileReader::readPurpose);
  }

  /**
   * Converts this object to a JSON tree.
   *
   * @return the JSON object
   */
  @Override
  public JsonObject toJson() {
    return ArtifactWriter.purpose(id, description);
  }
}
