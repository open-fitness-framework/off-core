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
 * The evaluator of a fitness decision (OFF 0.3 §11): exactly {@code id} and {@code version}.
 *
 * <p>Violation codes of {@link #read} and {@link #of}: {@code WRONG_JSON_TYPE}, {@code
 * MISSING_MEMBER}, {@code UNKNOWN_MEMBER}, {@code INVALID_URI}, {@code INVALID_VALUE}.
 *
 * @param id the evaluator identity, an absolute URI
 * @param version the evaluator version, non-empty
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §11</a>
 */
public record Evaluator(String id, String version) implements JsonConvertible {

  /**
   * Creates the object; prefer {@link #of}, which returns violations instead.
   *
   * @throws IllegalArgumentException if the components break a rule of §11
   */
  public Evaluator {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(version, "version");
    ReportReader.require(
        ArtifactWriter.evaluator(id, version), DecisionReader::readEvaluator, "Evaluator");
  }

  /**
   * Builds the object with the checks of reading.
   *
   * @param id the id ({@code null} = absent)
   * @param version the version ({@code null} = absent)
   * @return the object or the violations
   */
  public static Validation<Evaluator> of(@Nullable String id, @Nullable String version) {
    return read(ArtifactWriter.evaluator(id, version));
  }

  /**
   * Reads the JSON form; pointers are relative to it.
   *
   * @param json the JSON value
   * @return the model object or all violations
   */
  public static Validation<Evaluator> read(JsonValue json) {
    return ReportReader.read(json, DecisionReader::readEvaluator);
  }

  /**
   * Converts this object to a JSON tree.
   *
   * @return the JSON object
   */
  @Override
  public JsonObject toJson() {
    return ArtifactWriter.evaluator(id, version);
  }
}
