package org.openfitnessframework.off.core.model;

import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.json.JsonConvertible;
import org.openfitnessframework.off.core.json.JsonObject;
import org.openfitnessframework.off.core.json.JsonValue;
import org.openfitnessframework.off.core.model.internal.ReportReader;
import org.openfitnessframework.off.core.model.internal.ReportWriter;

/**
 * The {@code result} of a test record (OFF 0.3 §6.3): {@code outcome} and optional {@code reason},
 * which is allowed only with {@code earl:cantTell}.
 *
 * <p>Violation codes of {@link #read} and {@link #of}: {@code WRONG_JSON_TYPE}, {@code
 * MISSING_MEMBER}, {@code UNKNOWN_MEMBER}, {@code INVALID_ENUM_VALUE} (outcome), {@code
 * INVALID_VALUE} (reason not allowed or unknown; interim behaviour of <a
 * href="https://github.com/open-fitness-framework/off-specification/issues/11">off-specification#11</a>).
 *
 * @param outcome the EARL outcome
 * @param reason the optional reason, only with {@link Outcome#CANT_TELL}
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §6.3</a>
 */
public record TestResult(Outcome outcome, @Nullable ResultReason reason)
    implements JsonConvertible {

  /**
   * Creates a result; prefer {@link #of}, which returns violations instead.
   *
   * @throws IllegalArgumentException if the result breaks a rule of §6.3
   */
  public TestResult {
    Objects.requireNonNull(outcome, "outcome");
    ReportReader.require(
        ReportWriter.testResult(outcome, reason), ReportReader::readTestResult, "TestResult");
  }

  /**
   * Builds a result with the checks of reading.
   *
   * @param outcome the outcome ({@code null} = absent)
   * @param reason the optional reason
   * @return the result or the violations
   */
  public static Validation<TestResult> of(
      @Nullable Outcome outcome, @Nullable ResultReason reason) {
    return read(ReportWriter.testResult(outcome, reason));
  }

  /**
   * Reads a test result; pointers are relative to it.
   *
   * @param json the JSON value
   * @return the result or all violations
   */
  public static Validation<TestResult> read(JsonValue json) {
    return ReportReader.read(json, ReportReader::readTestResult);
  }

  /**
   * Converts this result to a JSON tree.
   *
   * @return the JSON object
   */
  @Override
  public JsonObject toJson() {
    return ReportWriter.testResult(outcome, reason);
  }
}
