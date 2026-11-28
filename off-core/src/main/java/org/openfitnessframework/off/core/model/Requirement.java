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
 * One requirement of a fitness profile (OFF 0.3 §5.2).
 *
 * <p>Read on its own, extension values in {@code evidence} count as undeclared.
 *
 * <p>Violation codes of {@link #read} and {@link Builder#build}: {@code WRONG_JSON_TYPE}, {@code
 * MISSING_MEMBER}, {@code UNKNOWN_MEMBER}, {@code INVALID_LOCAL_ID}, and the codes of {@link
 * Statement}, {@link Condition} and {@link EvidenceConstraints}.
 *
 * @param id the local identifier
 * @param description the human-readable explanation
 * @param statement the pinned definition and its parameters
 * @param condition the condition applied to the comparison value
 * @param evidence optional evidence constraints
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §5.2</a>
 */
public record Requirement(
    String id,
    String description,
    Statement statement,
    Condition condition,
    @Nullable EvidenceConstraints evidence)
    implements JsonConvertible {

  /**
   * Creates the object; prefer {@link #builder()}, which returns violations instead.
   *
   * @throws IllegalArgumentException if the components break a rule of §5.2
   */
  public Requirement {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(description, "description");
    Objects.requireNonNull(statement, "statement");
    Objects.requireNonNull(condition, "condition");
    ReportReader.require(
        ArtifactWriter.requirement(id, description, statement, condition, evidence),
        ProfileReader::readRequirement,
        "Requirement");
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
  public static Validation<Requirement> read(JsonValue json) {
    return ReportReader.read(json, ProfileReader::readRequirement);
  }

  /**
   * Converts this object to a JSON tree.
   *
   * @return the JSON object
   */
  @Override
  public JsonObject toJson() {
    return ArtifactWriter.requirement(id, description, statement, condition, evidence);
  }

  /**
   * Builds {@link Requirement} objects; unset members are absent and reported exactly like missing
   * JSON members.
   */
  public static final class Builder {
    private @Nullable String id;
    private @Nullable String description;
    private @Nullable Statement statement;
    private @Nullable Condition condition;
    private @Nullable EvidenceConstraints evidence;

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
     * Sets {@code description}.
     *
     * @param description the value, {@code null} for absent
     * @return this builder
     */
    public Builder description(@Nullable String description) {
      this.description = description;
      return this;
    }

    /**
     * Sets {@code statement}.
     *
     * @param statement the value, {@code null} for absent
     * @return this builder
     */
    public Builder statement(@Nullable Statement statement) {
      this.statement = statement;
      return this;
    }

    /**
     * Sets {@code condition}.
     *
     * @param condition the value, {@code null} for absent
     * @return this builder
     */
    public Builder condition(@Nullable Condition condition) {
      this.condition = condition;
      return this;
    }

    /**
     * Sets {@code evidence} (optional).
     *
     * @param evidence the value, {@code null} for absent
     * @return this builder
     */
    public Builder evidence(@Nullable EvidenceConstraints evidence) {
      this.evidence = evidence;
      return this;
    }

    /**
     * Runs the checks of reading on the equivalent JSON.
     *
     * @return the model object or the violations
     */
    public Validation<Requirement> build() {
      return read(ArtifactWriter.requirement(id, description, statement, condition, evidence));
    }
  }
}
