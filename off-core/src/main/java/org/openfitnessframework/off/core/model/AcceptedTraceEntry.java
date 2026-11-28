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
 * An {@code acceptedTrace} entry of a requirement result (OFF 0.3 §11).
 *
 * <p>Violation codes of {@link #read} and {@link #of}: {@code WRONG_JSON_TYPE}, {@code
 * MISSING_MEMBER}, {@code UNKNOWN_MEMBER}, {@code INVALID_URI}, {@code HTTPS_REQUIRED}, {@code
 * FRAGMENT_NOT_ALLOWED}, {@code INVALID_LOCAL_ID}, {@code INVALID_ENUM_VALUE}.
 *
 * @param report the report {@code id}, an HTTPS URI without fragment
 * @param assertion the record's local identifier
 * @param predicate the predicate result
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §11</a>
 */
public record AcceptedTraceEntry(String report, String assertion, PredicateResult predicate)
    implements JsonConvertible {

  /**
   * Creates the object; prefer {@link #of}, which returns violations instead.
   *
   * @throws IllegalArgumentException if the components break a rule of §11
   */
  public AcceptedTraceEntry {
    Objects.requireNonNull(report, "report");
    Objects.requireNonNull(assertion, "assertion");
    Objects.requireNonNull(predicate, "predicate");
    ReportReader.require(
        ArtifactWriter.acceptedTraceEntry(report, assertion, predicate),
        DecisionReader::readAccepted,
        "AcceptedTraceEntry");
  }

  /**
   * Builds the object with the checks of reading.
   *
   * @param report the report ({@code null} = absent)
   * @param assertion the assertion ({@code null} = absent)
   * @param predicate the predicate ({@code null} = absent)
   * @return the object or the violations
   */
  public static Validation<AcceptedTraceEntry> of(
      @Nullable String report, @Nullable String assertion, @Nullable PredicateResult predicate) {
    return read(ArtifactWriter.acceptedTraceEntry(report, assertion, predicate));
  }

  /**
   * Reads the JSON form; pointers are relative to it.
   *
   * @param json the JSON value
   * @return the model object or all violations
   */
  public static Validation<AcceptedTraceEntry> read(JsonValue json) {
    return ReportReader.read(json, DecisionReader::readAccepted);
  }

  /**
   * Converts this object to a JSON tree.
   *
   * @return the JSON object
   */
  @Override
  public JsonObject toJson() {
    return ArtifactWriter.acceptedTraceEntry(report, assertion, predicate);
  }
}
