package org.openfitnessframework.off.core.model;

import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.json.JsonConvertible;
import org.openfitnessframework.off.core.json.JsonObject;
import org.openfitnessframework.off.core.json.JsonValue;
import org.openfitnessframework.off.core.model.internal.ReportReader;
import org.openfitnessframework.off.core.model.internal.ReportWriter;
import org.openfitnessframework.off.core.value.TypedValue;

/**
 * A test or measurement record of a report (OFF 0.3 §6.3).
 *
 * <p>A {@code test} record has {@code result} and neither {@code executionStatus} nor {@code
 * value}. A {@code measurement} record has {@code executionStatus} and no {@code result}, and has
 * {@code value} exactly when the status is {@code completed}. Evidence references are resolved only
 * inside a {@link FitnessReport}.
 *
 * <p>Violation codes of {@link #read} and {@link Builder#build}: {@code WRONG_JSON_TYPE}, {@code
 * MISSING_MEMBER}, {@code UNKNOWN_MEMBER}, {@code INVALID_LOCAL_ID}, {@code INVALID_ENUM_VALUE},
 * {@code INVALID_URI}, {@code INVALID_DIGEST}, {@code NOT_AN_INTEGER}, {@code
 * INTEGER_OUT_OF_RANGE}, {@code RECORD_FORM_MISMATCH}, {@code INVALID_VALUE}, {@code
 * DUPLICATE_LOCAL_ID} (evidence ID listed twice), and the typed value codes {@code
 * INVALID_TYPED_VALUE}, {@code INVALID_DECIMAL}, {@code INVALID_INTEGER_STRING}.
 *
 * @param id local identifier, unique among the records of the report
 * @param kind test or measurement
 * @param definition the pinned criterion or metric
 * @param parameters the parameters, any JSON with integer-only numbers
 * @param assertedBy optional assertor, an absolute URI
 * @param result the result of a test record, otherwise {@code null}
 * @param executionStatus the status of a measurement record, otherwise {@code null}
 * @param value the value of a completed measurement, otherwise {@code null}
 * @param details optional definition-specific details, any JSON with integer-only numbers
 * @param evidence local evidence IDs
 * @param limitations free-text limitations
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §6.3</a>
 */
public record AssertionRecord(
    String id,
    RecordKind kind,
    ArtifactRef definition,
    JsonObject parameters,
    @Nullable String assertedBy,
    @Nullable TestResult result,
    @Nullable ExecutionStatus executionStatus,
    @Nullable TypedValue value,
    @Nullable JsonObject details,
    List<String> evidence,
    List<String> limitations)
    implements JsonConvertible {

  /**
   * Creates the object; prefer {@link #builder()}, which returns violations instead.
   *
   * @throws IllegalArgumentException if the components break a rule of §6.3
   */
  public AssertionRecord {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(kind, "kind");
    Objects.requireNonNull(definition, "definition");
    Objects.requireNonNull(parameters, "parameters");
    evidence = List.copyOf(Objects.requireNonNull(evidence, "evidence"));
    limitations = List.copyOf(Objects.requireNonNull(limitations, "limitations"));
    ReportReader.require(
        ReportWriter.assertionRecord(
            id,
            kind,
            definition,
            parameters,
            assertedBy,
            result,
            executionStatus,
            value,
            details,
            evidence,
            limitations),
        ReportReader::readAssertionRecord,
        "AssertionRecord");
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
  public static Validation<AssertionRecord> read(JsonValue json) {
    return ReportReader.read(json, ReportReader::readAssertionRecord);
  }

  /**
   * Converts this object to a JSON tree.
   *
   * @return the JSON object
   */
  @Override
  public JsonObject toJson() {
    return ReportWriter.assertionRecord(
        id,
        kind,
        definition,
        parameters,
        assertedBy,
        result,
        executionStatus,
        value,
        details,
        evidence,
        limitations);
  }

  /**
   * Builds a {@link AssertionRecord}; unset members are absent and reported exactly like missing
   * JSON members.
   */
  public static final class Builder {
    private @Nullable String id;
    private @Nullable RecordKind kind;
    private @Nullable ArtifactRef definition;
    private @Nullable JsonObject parameters;
    private @Nullable String assertedBy;
    private @Nullable TestResult result;
    private @Nullable ExecutionStatus executionStatus;
    private @Nullable TypedValue value;
    private @Nullable JsonObject details;
    private @Nullable List<String> evidence;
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
     * Sets {@code kind}.
     *
     * @param kind the value, {@code null} for absent
     * @return this builder
     */
    public Builder kind(@Nullable RecordKind kind) {
      this.kind = kind;
      return this;
    }

    /**
     * Sets {@code definition}.
     *
     * @param definition the value, {@code null} for absent
     * @return this builder
     */
    public Builder definition(@Nullable ArtifactRef definition) {
      this.definition = definition;
      return this;
    }

    /**
     * Sets {@code parameters}.
     *
     * @param parameters the value, {@code null} for absent
     * @return this builder
     */
    public Builder parameters(@Nullable JsonObject parameters) {
      this.parameters = parameters;
      return this;
    }

    /**
     * Sets {@code assertedBy} (optional).
     *
     * @param assertedBy the value, {@code null} for absent
     * @return this builder
     */
    public Builder assertedBy(@Nullable String assertedBy) {
      this.assertedBy = assertedBy;
      return this;
    }

    /**
     * Sets {@code result} (optional).
     *
     * @param result the value, {@code null} for absent
     * @return this builder
     */
    public Builder result(@Nullable TestResult result) {
      this.result = result;
      return this;
    }

    /**
     * Sets {@code executionStatus} (optional).
     *
     * @param executionStatus the value, {@code null} for absent
     * @return this builder
     */
    public Builder executionStatus(@Nullable ExecutionStatus executionStatus) {
      this.executionStatus = executionStatus;
      return this;
    }

    /**
     * Sets {@code value} (optional).
     *
     * @param value the value, {@code null} for absent
     * @return this builder
     */
    public Builder value(@Nullable TypedValue value) {
      this.value = value;
      return this;
    }

    /**
     * Sets {@code details} (optional).
     *
     * @param details the value, {@code null} for absent
     * @return this builder
     */
    public Builder details(@Nullable JsonObject details) {
      this.details = details;
      return this;
    }

    /**
     * Sets {@code evidence}.
     *
     * @param evidence the value, {@code null} for absent
     * @return this builder
     */
    public Builder evidence(@Nullable List<String> evidence) {
      this.evidence = evidence;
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
    public Validation<AssertionRecord> build() {
      return read(
          ReportWriter.assertionRecord(
              id,
              kind,
              definition,
              parameters,
              assertedBy,
              result,
              executionStatus,
              value,
              details,
              evidence,
              limitations));
    }
  }
}
