package org.openfitnessframework.off.core.model;

import java.util.List;
import org.jspecify.annotations.Nullable;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.json.JsonConvertible;
import org.openfitnessframework.off.core.json.JsonObject;
import org.openfitnessframework.off.core.json.JsonValue;
import org.openfitnessframework.off.core.model.internal.ArtifactWriter;
import org.openfitnessframework.off.core.model.internal.ProfileReader;
import org.openfitnessframework.off.core.model.internal.ReportReader;

/**
 * Evidence constraints of a requirement (OFF 0.3 §5.3). Every member is optional; absent members
 * add no restriction and no default is filled in.
 *
 * <p>Read on its own, {@code sampled} (E1) and {@code retrievable} (E2) count as undeclared.
 *
 * <p>Violation codes of {@link #read} and {@link Builder#build}: {@code WRONG_JSON_TYPE}, {@code
 * UNKNOWN_MEMBER}, {@code EMPTY_ARRAY}, {@code DUPLICATE_ENTRY}, {@code INVALID_URI}, {@code
 * HTTPS_REQUIRED}, {@code INVALID_DURATION}, {@code INVALID_ENUM_VALUE}, {@code
 * UNDECLARED_EXTENSION}, and the codes of {@link ArtifactRef}.
 *
 * @param allowedIssuers optional non-empty set of HTTPS issuer URIs
 * @param allowedMethods optional non-empty set of pinned methods
 * @param maxAssessmentAgeSeconds optional maximum assessment age in seconds
 * @param allowedCoverage optional set of coverage kinds, may be empty
 * @param evidenceAccess optional evidence access level
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §5.3</a>
 */
public record EvidenceConstraints(
    @Nullable List<String> allowedIssuers,
    @Nullable List<ArtifactRef> allowedMethods,
    @Nullable Long maxAssessmentAgeSeconds,
    @Nullable List<CoverageKind> allowedCoverage,
    @Nullable EvidenceAccess evidenceAccess)
    implements JsonConvertible {

  /**
   * Creates the object; prefer {@link #builder()}, which returns violations instead.
   *
   * @throws IllegalArgumentException if the components break a rule of §5.3
   */
  public EvidenceConstraints {
    allowedIssuers = allowedIssuers == null ? null : List.copyOf(allowedIssuers);
    allowedMethods = allowedMethods == null ? null : List.copyOf(allowedMethods);
    allowedCoverage = allowedCoverage == null ? null : List.copyOf(allowedCoverage);
    ReportReader.require(
        ArtifactWriter.evidenceConstraints(
            allowedIssuers,
            allowedMethods,
            maxAssessmentAgeSeconds,
            allowedCoverage,
            evidenceAccess),
        ProfileReader::readEvidence,
        "EvidenceConstraints");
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
  public static Validation<EvidenceConstraints> read(JsonValue json) {
    return ReportReader.read(json, ProfileReader::readEvidence);
  }

  /**
   * Converts this object to a JSON tree.
   *
   * @return the JSON object
   */
  @Override
  public JsonObject toJson() {
    return ArtifactWriter.evidenceConstraints(
        allowedIssuers, allowedMethods, maxAssessmentAgeSeconds, allowedCoverage, evidenceAccess);
  }

  /**
   * Builds {@link EvidenceConstraints} objects; unset members are absent and reported exactly like
   * missing JSON members.
   */
  public static final class Builder {
    private @Nullable List<String> allowedIssuers;
    private @Nullable List<ArtifactRef> allowedMethods;
    private @Nullable Long maxAssessmentAgeSeconds;
    private @Nullable List<CoverageKind> allowedCoverage;
    private @Nullable EvidenceAccess evidenceAccess;

    private Builder() {}

    /**
     * Sets {@code allowedIssuers} (optional).
     *
     * @param allowedIssuers the value, {@code null} for absent
     * @return this builder
     */
    public Builder allowedIssuers(@Nullable List<String> allowedIssuers) {
      this.allowedIssuers = allowedIssuers;
      return this;
    }

    /**
     * Sets {@code allowedMethods} (optional).
     *
     * @param allowedMethods the value, {@code null} for absent
     * @return this builder
     */
    public Builder allowedMethods(@Nullable List<ArtifactRef> allowedMethods) {
      this.allowedMethods = allowedMethods;
      return this;
    }

    /**
     * Sets {@code maxAssessmentAgeSeconds} (optional).
     *
     * @param maxAssessmentAgeSeconds the value, {@code null} for absent
     * @return this builder
     */
    public Builder maxAssessmentAgeSeconds(@Nullable Long maxAssessmentAgeSeconds) {
      this.maxAssessmentAgeSeconds = maxAssessmentAgeSeconds;
      return this;
    }

    /**
     * Sets {@code allowedCoverage} (optional).
     *
     * @param allowedCoverage the value, {@code null} for absent
     * @return this builder
     */
    public Builder allowedCoverage(@Nullable List<CoverageKind> allowedCoverage) {
      this.allowedCoverage = allowedCoverage;
      return this;
    }

    /**
     * Sets {@code evidenceAccess} (optional).
     *
     * @param evidenceAccess the value, {@code null} for absent
     * @return this builder
     */
    public Builder evidenceAccess(@Nullable EvidenceAccess evidenceAccess) {
      this.evidenceAccess = evidenceAccess;
      return this;
    }

    /**
     * Runs the checks of reading on the equivalent JSON.
     *
     * @return the model object or the violations
     */
    public Validation<EvidenceConstraints> build() {
      return read(
          ArtifactWriter.evidenceConstraints(
              allowedIssuers,
              allowedMethods,
              maxAssessmentAgeSeconds,
              allowedCoverage,
              evidenceAccess));
    }
  }
}
