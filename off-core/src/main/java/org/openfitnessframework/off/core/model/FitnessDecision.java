package org.openfitnessframework.off.core.model;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.json.JsonConvertible;
import org.openfitnessframework.off.core.json.JsonLimits;
import org.openfitnessframework.off.core.json.JsonObject;
import org.openfitnessframework.off.core.json.JsonValue;
import org.openfitnessframework.off.core.json.OffJson;
import org.openfitnessframework.off.core.model.internal.ArtifactWriter;
import org.openfitnessframework.off.core.model.internal.DecisionReader;
import org.openfitnessframework.off.core.model.internal.ReportReader;

/**
 * A fitness decision (OFF 0.3 §11).
 *
 * <p>{@code specVersion} and {@code type} are fixed and not stored. {@code result} is always
 * written, as {@code null} when there is none. Semantics that need the request or profile (one
 * result per requirement, {@code decidedAt} not before {@code evaluatedAt}, outcomes against
 * traces) are not checked here.
 *
 * <p>Violation codes of {@link #read} and {@link Builder#build}: {@code WRONG_JSON_TYPE}, {@code
 * MISSING_MEMBER}, {@code UNKNOWN_MEMBER}, {@code SPEC_VERSION_MISMATCH}, {@code
 * INVALID_ENUM_VALUE} (also for another {@code type}), {@code INVALID_URI}, {@code
 * INVALID_TIMESTAMP}, {@code DUPLICATE_LOCAL_ID}, {@code DECISION_FORM_MISMATCH}, {@code
 * INVALID_REASON_CODE}, {@code UNSUPPORTED_EXTENSION} (for {@code statusChecks}), and the codes of
 * {@link Evaluator}, {@link RequirementResult} and {@link DecisionError}.
 *
 * @param id the decision identity, an absolute URI
 * @param request the pinned evaluation request
 * @param evaluator the evaluator
 * @param decidedAt the time of the decision
 * @param evaluationStatus the evaluation status
 * @param result the result; {@code null} exactly when the evaluation failed
 * @param requirementResults the requirement results, unique IDs
 * @param errors the errors; empty exactly when the status is {@code completed}
 * @param limitations the material bounds of the decision
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §11</a>
 */
public record FitnessDecision(
    String id,
    ArtifactRef request,
    Evaluator evaluator,
    Instant decidedAt,
    EvaluationStatus evaluationStatus,
    @Nullable DecisionResult result,
    List<RequirementResult> requirementResults,
    List<DecisionError> errors,
    List<String> limitations)
    implements JsonConvertible {

  /**
   * Creates the object; prefer {@link #builder()}, which returns violations instead.
   *
   * @throws IllegalArgumentException if the components break a rule of §11
   */
  public FitnessDecision {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(request, "request");
    Objects.requireNonNull(evaluator, "evaluator");
    Objects.requireNonNull(decidedAt, "decidedAt");
    Objects.requireNonNull(evaluationStatus, "evaluationStatus");
    requirementResults =
        List.copyOf(Objects.requireNonNull(requirementResults, "requirementResults"));
    errors = List.copyOf(Objects.requireNonNull(errors, "errors"));
    limitations = List.copyOf(Objects.requireNonNull(limitations, "limitations"));
    ReportReader.require(
        ArtifactWriter.fitnessDecision(
            id,
            request,
            evaluator,
            decidedAt,
            evaluationStatus,
            result,
            requirementResults,
            errors,
            limitations),
        DecisionReader::readDecision,
        "FitnessDecision");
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
  public static Validation<FitnessDecision> read(JsonValue json) {
    return ReportReader.read(json, DecisionReader::readDecision);
  }

  /**
   * Reads from JSON bytes with the strict reader and default limits.
   *
   * @param bytes the document bytes
   * @return the model object or all violations (reader violations if the bytes are not valid JSON)
   */
  public static Validation<FitnessDecision> read(byte[] bytes) {
    return read(bytes, JsonLimits.DEFAULTS);
  }

  /**
   * Reads from JSON bytes with the strict reader and the given limits.
   *
   * @param bytes the document bytes
   * @param limits the reader limits
   * @return the model object or all violations (reader violations if the bytes are not valid JSON)
   */
  public static Validation<FitnessDecision> read(byte[] bytes, JsonLimits limits) {
    Validation<JsonValue> tree = OffJson.parse(bytes, limits);
    return tree.isValid() ? read(tree.value()) : Validation.invalid(tree.violations());
  }

  /**
   * Converts this object to a JSON tree.
   *
   * @return the JSON object
   */
  @Override
  public JsonObject toJson() {
    return ArtifactWriter.fitnessDecision(
        id,
        request,
        evaluator,
        decidedAt,
        evaluationStatus,
        result,
        requirementResults,
        errors,
        limitations);
  }

  /**
   * Builds {@link FitnessDecision} objects; unset members are absent and reported exactly like
   * missing JSON members.
   */
  public static final class Builder {
    private @Nullable String id;
    private @Nullable ArtifactRef request;
    private @Nullable Evaluator evaluator;
    private @Nullable Instant decidedAt;
    private @Nullable EvaluationStatus evaluationStatus;
    private @Nullable DecisionResult result;
    private @Nullable List<RequirementResult> requirementResults;
    private @Nullable List<DecisionError> errors;
    private @Nullable List<String> limitations;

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
     * Sets {@code request}.
     *
     * @param request the value, {@code null} for absent
     * @return this builder
     */
    public Builder request(@Nullable ArtifactRef request) {
      this.request = request;
      return this;
    }

    /**
     * Sets {@code evaluator}.
     *
     * @param evaluator the value, {@code null} for absent
     * @return this builder
     */
    public Builder evaluator(@Nullable Evaluator evaluator) {
      this.evaluator = evaluator;
      return this;
    }

    /**
     * Sets {@code decidedAt}.
     *
     * @param decidedAt the value, {@code null} for absent
     * @return this builder
     */
    public Builder decidedAt(@Nullable Instant decidedAt) {
      this.decidedAt = decidedAt;
      return this;
    }

    /**
     * Sets {@code evaluationStatus}.
     *
     * @param evaluationStatus the value, {@code null} for absent
     * @return this builder
     */
    public Builder evaluationStatus(@Nullable EvaluationStatus evaluationStatus) {
      this.evaluationStatus = evaluationStatus;
      return this;
    }

    /**
     * Sets {@code result}; {@code null} is written as JSON {@code null}.
     *
     * @param result the value, {@code null} for JSON null
     * @return this builder
     */
    public Builder result(@Nullable DecisionResult result) {
      this.result = result;
      return this;
    }

    /**
     * Sets {@code requirementResults}.
     *
     * @param requirementResults the value, {@code null} for absent
     * @return this builder
     */
    public Builder requirementResults(@Nullable List<RequirementResult> requirementResults) {
      this.requirementResults = requirementResults;
      return this;
    }

    /**
     * Sets {@code errors}.
     *
     * @param errors the value, {@code null} for absent
     * @return this builder
     */
    public Builder errors(@Nullable List<DecisionError> errors) {
      this.errors = errors;
      return this;
    }

    /**
     * Sets {@code limitations}.
     *
     * @param limitations the value, {@code null} for absent
     * @return this builder
     */
    public Builder limitations(@Nullable List<String> limitations) {
      this.limitations = limitations;
      return this;
    }

    /**
     * Runs the checks of reading on the equivalent JSON.
     *
     * @return the model object or the violations
     */
    public Validation<FitnessDecision> build() {
      return read(
          ArtifactWriter.fitnessDecision(
              id,
              request,
              evaluator,
              decidedAt,
              evaluationStatus,
              result,
              requirementResults,
              errors,
              limitations));
    }
  }
}
