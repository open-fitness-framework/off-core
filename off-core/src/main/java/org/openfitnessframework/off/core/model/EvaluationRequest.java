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
 * An evaluation request (OFF 0.3 §9).
 *
 * <p>{@code specVersion} and {@code type} are fixed and not stored. Extension members ({@code
 * verificationResources}, scope {@code selection}) never occur in a valid request.
 *
 * <p>Violation codes of {@link #read} and {@link Builder#build}: {@code WRONG_JSON_TYPE}, {@code
 * MISSING_MEMBER}, {@code UNKNOWN_MEMBER} (also for {@code coverage}), {@code
 * SPEC_VERSION_MISMATCH}, {@code INVALID_ENUM_VALUE} (also for another {@code type}), {@code
 * INVALID_URI}, {@code INVALID_TIMESTAMP}, {@code EMPTY_ARRAY} ({@code requiredExtensions}, §4.1),
 * {@code DUPLICATE_ENTRY}, {@code UNSUPPORTED_EXTENSION}, {@code UNDECLARED_EXTENSION}, and the
 * codes of {@link AssetBinding}, {@link Scope} and {@link ArtifactRef}.
 *
 * @param id the request identity, an absolute URI
 * @param subject the snapshot to evaluate
 * @param scope the scope, always whole
 * @param purpose the purpose URI
 * @param profile the pinned profile
 * @param trustPolicy the pinned trust policy
 * @param evaluatedAt the evaluation instant
 * @param reportResources the pinned report bytes, may be empty, duplicates allowed
 * @param requiredExtensions the extension declarations; {@code null} if absent, otherwise non-empty
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §9</a>
 */
public record EvaluationRequest(
    String id,
    AssetBinding subject,
    Scope scope,
    String purpose,
    ArtifactRef profile,
    ArtifactRef trustPolicy,
    Instant evaluatedAt,
    List<ArtifactRef> reportResources,
    @Nullable List<String> requiredExtensions)
    implements JsonConvertible {

  /**
   * Creates the object; prefer {@link #builder()}, which returns violations instead.
   *
   * @throws IllegalArgumentException if the components break a rule of §9
   */
  public EvaluationRequest {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(subject, "subject");
    Objects.requireNonNull(scope, "scope");
    Objects.requireNonNull(purpose, "purpose");
    Objects.requireNonNull(profile, "profile");
    Objects.requireNonNull(trustPolicy, "trustPolicy");
    Objects.requireNonNull(evaluatedAt, "evaluatedAt");
    reportResources = List.copyOf(Objects.requireNonNull(reportResources, "reportResources"));
    requiredExtensions = requiredExtensions == null ? null : List.copyOf(requiredExtensions);
    ReportReader.require(
        ArtifactWriter.evaluationRequest(
            id,
            subject,
            scope,
            purpose,
            profile,
            trustPolicy,
            evaluatedAt,
            reportResources,
            requiredExtensions),
        DecisionReader::readRequest,
        "EvaluationRequest");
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
  public static Validation<EvaluationRequest> read(JsonValue json) {
    return ReportReader.read(json, DecisionReader::readRequest);
  }

  /**
   * Reads from JSON bytes with the strict reader and default limits.
   *
   * @param bytes the document bytes
   * @return the model object or all violations (reader violations if the bytes are not valid JSON)
   */
  public static Validation<EvaluationRequest> read(byte[] bytes) {
    return read(bytes, JsonLimits.DEFAULTS);
  }

  /**
   * Reads from JSON bytes with the strict reader and the given limits.
   *
   * @param bytes the document bytes
   * @param limits the reader limits
   * @return the model object or all violations (reader violations if the bytes are not valid JSON)
   */
  public static Validation<EvaluationRequest> read(byte[] bytes, JsonLimits limits) {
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
    return ArtifactWriter.evaluationRequest(
        id,
        subject,
        scope,
        purpose,
        profile,
        trustPolicy,
        evaluatedAt,
        reportResources,
        requiredExtensions);
  }

  /**
   * Builds {@link EvaluationRequest} objects; unset members are absent and reported exactly like
   * missing JSON members.
   */
  public static final class Builder {
    private @Nullable String id;
    private @Nullable AssetBinding subject;
    private @Nullable Scope scope;
    private @Nullable String purpose;
    private @Nullable ArtifactRef profile;
    private @Nullable ArtifactRef trustPolicy;
    private @Nullable Instant evaluatedAt;
    private @Nullable List<ArtifactRef> reportResources;
    private @Nullable List<String> requiredExtensions;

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
     * Sets {@code subject}.
     *
     * @param subject the value, {@code null} for absent
     * @return this builder
     */
    public Builder subject(@Nullable AssetBinding subject) {
      this.subject = subject;
      return this;
    }

    /**
     * Sets {@code scope}.
     *
     * @param scope the value, {@code null} for absent
     * @return this builder
     */
    public Builder scope(@Nullable Scope scope) {
      this.scope = scope;
      return this;
    }

    /**
     * Sets {@code purpose}.
     *
     * @param purpose the value, {@code null} for absent
     * @return this builder
     */
    public Builder purpose(@Nullable String purpose) {
      this.purpose = purpose;
      return this;
    }

    /**
     * Sets {@code profile}.
     *
     * @param profile the value, {@code null} for absent
     * @return this builder
     */
    public Builder profile(@Nullable ArtifactRef profile) {
      this.profile = profile;
      return this;
    }

    /**
     * Sets {@code trustPolicy}.
     *
     * @param trustPolicy the value, {@code null} for absent
     * @return this builder
     */
    public Builder trustPolicy(@Nullable ArtifactRef trustPolicy) {
      this.trustPolicy = trustPolicy;
      return this;
    }

    /**
     * Sets {@code evaluatedAt}.
     *
     * @param evaluatedAt the value, {@code null} for absent
     * @return this builder
     */
    public Builder evaluatedAt(@Nullable Instant evaluatedAt) {
      this.evaluatedAt = evaluatedAt;
      return this;
    }

    /**
     * Sets {@code reportResources}.
     *
     * @param reportResources the value, {@code null} for absent
     * @return this builder
     */
    public Builder reportResources(@Nullable List<ArtifactRef> reportResources) {
      this.reportResources = reportResources;
      return this;
    }

    /**
     * Sets {@code requiredExtensions} (optional).
     *
     * @param requiredExtensions the value, {@code null} for absent
     * @return this builder
     */
    public Builder requiredExtensions(@Nullable List<String> requiredExtensions) {
      this.requiredExtensions = requiredExtensions;
      return this;
    }

    /**
     * Runs the checks of reading on the equivalent JSON.
     *
     * @return the model object or the violations
     */
    public Validation<EvaluationRequest> build() {
      return read(
          ArtifactWriter.evaluationRequest(
              id,
              subject,
              scope,
              purpose,
              profile,
              trustPolicy,
              evaluatedAt,
              reportResources,
              requiredExtensions));
    }
  }
}
