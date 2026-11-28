package org.openfitnessframework.off.core.model;

import java.util.List;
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
 * An {@code excludedTrace} entry of a requirement result (OFF 0.3 §11).
 *
 * <p>Violation codes of {@link #read} and {@link #of}: {@code WRONG_JSON_TYPE}, {@code
 * MISSING_MEMBER}, {@code UNKNOWN_MEMBER}, {@code INVALID_URI}, {@code HTTPS_REQUIRED}, {@code
 * FRAGMENT_NOT_ALLOWED}, {@code INVALID_LOCAL_ID}, {@code EMPTY_ARRAY}, {@code
 * INVALID_REASON_CODE}.
 *
 * @param report the report {@code id}, an HTTPS URI without fragment
 * @param assertion the record's local identifier, where applicable
 * @param reasons the reason codes, at least one
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §11</a>
 */
public record ExcludedTraceEntry(String report, @Nullable String assertion, List<String> reasons)
    implements JsonConvertible {

  /**
   * Creates the object; prefer {@link #of}, which returns violations instead.
   *
   * @throws IllegalArgumentException if the components break a rule of §11
   */
  public ExcludedTraceEntry {
    Objects.requireNonNull(report, "report");
    reasons = List.copyOf(Objects.requireNonNull(reasons, "reasons"));
    ReportReader.require(
        ArtifactWriter.excludedTraceEntry(report, assertion, reasons),
        DecisionReader::readExcluded,
        "ExcludedTraceEntry");
  }

  /**
   * Builds the object with the checks of reading.
   *
   * @param report the report ({@code null} = absent)
   * @param assertion the assertion ({@code null} = absent)
   * @param reasons the reasons ({@code null} = absent)
   * @return the object or the violations
   */
  public static Validation<ExcludedTraceEntry> of(
      @Nullable String report, @Nullable String assertion, @Nullable List<String> reasons) {
    return read(ArtifactWriter.excludedTraceEntry(report, assertion, reasons));
  }

  /**
   * Reads the JSON form; pointers are relative to it.
   *
   * @param json the JSON value
   * @return the model object or all violations
   */
  public static Validation<ExcludedTraceEntry> read(JsonValue json) {
    return ReportReader.read(json, DecisionReader::readExcluded);
  }

  /**
   * Converts this object to a JSON tree.
   *
   * @return the JSON object
   */
  @Override
  public JsonObject toJson() {
    return ArtifactWriter.excludedTraceEntry(report, assertion, reasons);
  }
}
