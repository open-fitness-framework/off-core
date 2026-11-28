package org.openfitnessframework.off.core.model;

import java.util.Objects;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.json.JsonConvertible;
import org.openfitnessframework.off.core.json.JsonObject;
import org.openfitnessframework.off.core.json.JsonValue;
import org.openfitnessframework.off.core.model.internal.ReportReader;
import org.openfitnessframework.off.core.model.internal.ReportWriter;

/**
 * A coverage object (OFF 0.3 §4.5). In the core it is always {@code {"kind": "complete"}}.
 *
 * <p>Read on its own, kind {@code sampled} (extension E1) counts as undeclared. Violation codes of
 * {@link #read}: {@code WRONG_JSON_TYPE}, {@code MISSING_MEMBER}, {@code UNKNOWN_MEMBER}, {@code
 * INVALID_ENUM_VALUE}, {@code UNDECLARED_EXTENSION}.
 *
 * @param kind the kind
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §4.5</a>
 */
public record Coverage(CoverageKind kind) implements JsonConvertible {

  /** The core coverage {@code {"kind": "complete"}}. */
  public static final Coverage COMPLETE = new Coverage(CoverageKind.COMPLETE);

  /** Creates a coverage. */
  public Coverage {
    Objects.requireNonNull(kind, "kind");
  }

  /**
   * Reads a coverage object; pointers are relative to it.
   *
   * @param json the JSON value
   * @return the coverage or all violations
   */
  public static Validation<Coverage> read(JsonValue json) {
    return ReportReader.read(json, ReportReader::readCoverage);
  }

  /**
   * Converts this coverage to a JSON tree.
   *
   * @return the JSON object
   */
  @Override
  public JsonObject toJson() {
    return ReportWriter.coverage(kind);
  }
}
