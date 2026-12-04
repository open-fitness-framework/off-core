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
 * The result of one requirement in a fitness decision (OFF 0.3 §11).
 *
 * <p>The reasons must contain the code of the outcome and no code of another outcome (§11); whether
 * the outcome fits the traces is evaluation semantics and not checked.
 *
 * <p>Violation codes of {@link #read} and {@link Builder#build}: {@code WRONG_JSON_TYPE}, {@code
 * MISSING_MEMBER}, {@code UNKNOWN_MEMBER}, {@code INVALID_LOCAL_ID}, {@code INVALID_ENUM_VALUE},
 * {@code EMPTY_ARRAY}, {@code DUPLICATE_ENTRY}, {@code INVALID_REASON_CODE}, {@code
 * UNSUPPORTED_EXTENSION} (for {@code advisory}), and the codes of the trace entries.
 *
 * @param id the requirement's local identifier
 * @param outcome the outcome
 * @param reasons the reason codes, a non-empty set
 * @param acceptedTrace the decisive records
 * @param excludedTrace the excluded reports or records
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §11</a>
 */
public record RequirementResult(
    String id,
    RequirementOutcome outcome,
    List<String> reasons,
    List<AcceptedTraceEntry> acceptedTrace,
    List<ExcludedTraceEntry> excludedTrace)
    implements JsonConvertible {

  /**
   * Creates the object; prefer {@link #builder()}, which returns violations instead.
   *
   * @throws IllegalArgumentException if the components break a rule of §11
   */
  public RequirementResult {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(outcome, "outcome");
    reasons = List.copyOf(Objects.requireNonNull(reasons, "reasons"));
    acceptedTrace = List.copyOf(Objects.requireNonNull(acceptedTrace, "acceptedTrace"));
    excludedTrace = List.copyOf(Objects.requireNonNull(excludedTrace, "excludedTrace"));
    ReportReader.require(
        ArtifactWriter.requirementResult(id, outcome, reasons, acceptedTrace, excludedTrace),
        DecisionReader::readRequirementResult,
        "RequirementResult");
  }

  /**
   * Starts a builder.
   *
   * @return an empty builder
   */
  public static Builder builder() {
    return new Builder();
  }

  /**
   * Reads the JSON form; pointers are relative to it.
   *
   * @param json the JSON value
   * @return the model object or all violations
   */
  public static Validation<RequirementResult> read(JsonValue json) {
    return ReportReader.read(json, DecisionReader::readRequirementResult);
  }

  /**
   * Converts this object to a JSON tree.
   *
   * @return the JSON object
   */
  @Override
  public JsonObject toJson() {
    return ArtifactWriter.requirementResult(id, outcome, reasons, acceptedTrace, excludedTrace);
  }

  /**
   * Builds {@link RequirementResult} objects; unset members are absent and reported exactly like
   * missing JSON members.
   */
  public static final class Builder {
    private @Nullable String id;
    private @Nullable RequirementOutcome outcome;
    private @Nullable List<String> reasons;
    private @Nullable List<AcceptedTraceEntry> acceptedTrace;
    private @Nullable List<ExcludedTraceEntry> excludedTrace;

    private Builder() {}

    /**
     * Sets {@code id}.
     *
     * @param id the value, {@code null} for absent
     * @return this builder
     */
    public Builder id(@Nullable String id) {
      this.id = id;
      return this;
    }

    /**
     * Sets {@code outcome}.
     *
     * @param outcome the value, {@code null} for absent
     * @return this builder
     */
    public Builder outcome(@Nullable RequirementOutcome outcome) {
      this.outcome = outcome;
      return this;
    }

    /**
     * Sets {@code reasons}.
     *
     * @param reasons the value, {@code null} for absent
     * @return this builder
     */
    public Builder reasons(@Nullable List<String> reasons) {
      this.reasons = reasons;
      return this;
    }

    /**
     * Sets {@code acceptedTrace}.
     *
     * @param acceptedTrace the value, {@code null} for absent
     * @return this builder
     */
    public Builder acceptedTrace(@Nullable List<AcceptedTraceEntry> acceptedTrace) {
      this.acceptedTrace = acceptedTrace;
      return this;
    }

    /**
     * Sets {@code excludedTrace}.
     *
     * @param excludedTrace the value, {@code null} for absent
     * @return this builder
     */
    public Builder excludedTrace(@Nullable List<ExcludedTraceEntry> excludedTrace) {
      this.excludedTrace = excludedTrace;
      return this;
    }

    /**
     * Runs the checks of reading on the equivalent JSON.
     *
     * @return the model object or the violations
     */
    public Validation<RequirementResult> build() {
      return read(
          ArtifactWriter.requirementResult(id, outcome, reasons, acceptedTrace, excludedTrace));
    }
  }
}
