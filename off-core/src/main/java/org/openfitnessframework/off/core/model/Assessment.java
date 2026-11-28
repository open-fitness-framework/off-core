package org.openfitnessframework.off.core.model;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.json.JsonConvertible;
import org.openfitnessframework.off.core.json.JsonObject;
import org.openfitnessframework.off.core.json.JsonValue;
import org.openfitnessframework.off.core.model.internal.ReportReader;
import org.openfitnessframework.off.core.model.internal.ReportWriter;

/**
 * The assessment of a report (OFF 0.3 §6.2), shared by all its records.
 *
 * <p>Violation codes of {@link #read} and {@link Builder#build}: {@code WRONG_JSON_TYPE}, {@code
 * MISSING_MEMBER}, {@code UNKNOWN_MEMBER}, {@code INVALID_URI}, {@code INVALID_ENUM_VALUE}, {@code
 * INVALID_DIGEST}, {@code INVALID_TIMESTAMP}, {@code INVALID_VALUE}, {@code TOOL_REQUIRED} (no tool
 * for {@code earl:automatic} or {@code earl:semiAuto}). The order of {@code startedAt} and {@code
 * endedAt} is not checked here; it is an admission rule of evaluation.
 *
 * @param id execution identity, an absolute URI
 * @param operator responsible person, organization or service, an absolute URI
 * @param mode the EARL mode
 * @param method the pinned procedure
 * @param startedAt optional start time
 * @param endedAt completion or attempt time
 * @param tools the tools; at least one for automatic and semi-automatic modes
 * @param configuration optional pinned configuration
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §6.2</a>
 */
public record Assessment(
    String id,
    String operator,
    AssessmentMode mode,
    ArtifactRef method,
    @Nullable Instant startedAt,
    Instant endedAt,
    List<Tool> tools,
    @Nullable ArtifactRef configuration)
    implements JsonConvertible {

  /**
   * Creates the object; prefer {@link #builder()}, which returns violations instead.
   *
   * @throws IllegalArgumentException if the components break a rule of §6.2
   */
  public Assessment {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(operator, "operator");
    Objects.requireNonNull(mode, "mode");
    Objects.requireNonNull(method, "method");
    Objects.requireNonNull(endedAt, "endedAt");
    tools = List.copyOf(Objects.requireNonNull(tools, "tools"));
    ReportReader.require(
        ReportWriter.assessment(
            id, operator, mode, method, startedAt, endedAt, tools, configuration),
        ReportReader::readAssessment,
        "Assessment");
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
  public static Validation<Assessment> read(JsonValue json) {
    return ReportReader.read(json, ReportReader::readAssessment);
  }

  /**
   * Converts this object to a JSON tree.
   *
   * @return the JSON object
   */
  @Override
  public JsonObject toJson() {
    return ReportWriter.assessment(
        id, operator, mode, method, startedAt, endedAt, tools, configuration);
  }

  /**
   * Builds a {@link Assessment}; unset members are absent and reported exactly like missing JSON
   * members.
   */
  public static final class Builder {
    private @Nullable String id;
    private @Nullable String operator;
    private @Nullable AssessmentMode mode;
    private @Nullable ArtifactRef method;
    private @Nullable Instant startedAt;
    private @Nullable Instant endedAt;
    private @Nullable List<Tool> tools;
    private @Nullable ArtifactRef configuration;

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
     * Sets {@code operator}.
     *
     * @param operator the value, {@code null} for absent
     * @return this builder
     */
    public Builder operator(@Nullable String operator) {
      this.operator = operator;
      return this;
    }

    /**
     * Sets {@code mode}.
     *
     * @param mode the value, {@code null} for absent
     * @return this builder
     */
    public Builder mode(@Nullable AssessmentMode mode) {
      this.mode = mode;
      return this;
    }

    /**
     * Sets {@code method}.
     *
     * @param method the value, {@code null} for absent
     * @return this builder
     */
    public Builder method(@Nullable ArtifactRef method) {
      this.method = method;
      return this;
    }

    /**
     * Sets {@code startedAt} (optional).
     *
     * @param startedAt the value, {@code null} for absent
     * @return this builder
     */
    public Builder startedAt(@Nullable Instant startedAt) {
      this.startedAt = startedAt;
      return this;
    }

    /**
     * Sets {@code endedAt}.
     *
     * @param endedAt the value, {@code null} for absent
     * @return this builder
     */
    public Builder endedAt(@Nullable Instant endedAt) {
      this.endedAt = endedAt;
      return this;
    }

    /**
     * Sets {@code tools}.
     *
     * @param tools the value, {@code null} for absent
     * @return this builder
     */
    public Builder tools(@Nullable List<Tool> tools) {
      this.tools = tools;
      return this;
    }

    /**
     * Sets {@code configuration} (optional).
     *
     * @param configuration the value, {@code null} for absent
     * @return this builder
     */
    public Builder configuration(@Nullable ArtifactRef configuration) {
      this.configuration = configuration;
      return this;
    }

    /**
     * Runs the checks of reading on the equivalent JSON.
     *
     * @return the model object or the violations
     */
    public Validation<Assessment> build() {
      return read(
          ReportWriter.assessment(
              id, operator, mode, method, startedAt, endedAt, tools, configuration));
    }
  }
}
