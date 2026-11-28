package org.openfitnessframework.off.core.model;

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
import org.openfitnessframework.off.core.model.internal.PolicyReader;
import org.openfitnessframework.off.core.model.internal.ReportReader;

/**
 * A local trust policy (OFF 0.3 §8.2).
 *
 * <p>{@code specVersion} and {@code type} are fixed and not stored. A policy has no {@code
 * allowedIssuers}. Extension members (E1, E2, E4) never occur in a valid policy.
 *
 * <p>Violation codes of {@link #read} and {@link Builder#build}: {@code WRONG_JSON_TYPE}, {@code
 * MISSING_MEMBER}, {@code UNKNOWN_MEMBER}, {@code SPEC_VERSION_MISMATCH}, {@code
 * INVALID_ENUM_VALUE} (also for another {@code type}), {@code INVALID_VALUE}, {@code INVALID_URI},
 * {@code EMPTY_ARRAY}, {@code DUPLICATE_ENTRY}, {@code INVALID_DURATION}, {@code
 * UNSUPPORTED_EXTENSION}, {@code UNDECLARED_EXTENSION}, and the codes of {@link TrustedIssuer}.
 *
 * @param id the policy identity, an absolute URI
 * @param version the immutable version, non-empty
 * @param trustedIssuers the trusted issuers, at least one, unique issuers and key IDs
 * @param allowedMethods optional non-empty set of pinned methods
 * @param maxAssessmentAgeSeconds optional maximum assessment age in seconds
 * @param allowedCoverage optional set of coverage kinds, may be empty
 * @param evidenceAccess optional evidence access level
 * @param requiredExtensions the extension declarations; {@code null} if absent, otherwise non-empty
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §8.2</a>
 */
public record TrustPolicy(
    String id,
    String version,
    List<TrustedIssuer> trustedIssuers,
    @Nullable List<ArtifactRef> allowedMethods,
    @Nullable Long maxAssessmentAgeSeconds,
    @Nullable List<CoverageKind> allowedCoverage,
    @Nullable EvidenceAccess evidenceAccess,
    @Nullable List<String> requiredExtensions)
    implements JsonConvertible {

  /**
   * Creates the object; prefer {@link #builder()}, which returns violations instead.
   *
   * @throws IllegalArgumentException if the components break a rule of §8.2
   */
  public TrustPolicy {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(version, "version");
    trustedIssuers = List.copyOf(Objects.requireNonNull(trustedIssuers, "trustedIssuers"));
    allowedMethods = allowedMethods == null ? null : List.copyOf(allowedMethods);
    allowedCoverage = allowedCoverage == null ? null : List.copyOf(allowedCoverage);
    requiredExtensions = requiredExtensions == null ? null : List.copyOf(requiredExtensions);
    ReportReader.require(
        ArtifactWriter.trustPolicy(
            id,
            version,
            trustedIssuers,
            allowedMethods,
            maxAssessmentAgeSeconds,
            allowedCoverage,
            evidenceAccess,
            requiredExtensions),
        PolicyReader::readPolicy,
        "TrustPolicy");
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
  public static Validation<TrustPolicy> read(JsonValue json) {
    return ReportReader.read(json, PolicyReader::readPolicy);
  }

  /**
   * Reads from JSON bytes with the strict reader and default limits.
   *
   * @param bytes the document bytes
   * @return the model object or all violations (reader violations if the bytes are not valid JSON)
   */
  public static Validation<TrustPolicy> read(byte[] bytes) {
    return read(bytes, JsonLimits.DEFAULTS);
  }

  /**
   * Reads from JSON bytes with the strict reader and the given limits.
   *
   * @param bytes the document bytes
   * @param limits the reader limits
   * @return the model object or all violations (reader violations if the bytes are not valid JSON)
   */
  public static Validation<TrustPolicy> read(byte[] bytes, JsonLimits limits) {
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
    return ArtifactWriter.trustPolicy(
        id,
        version,
        trustedIssuers,
        allowedMethods,
        maxAssessmentAgeSeconds,
        allowedCoverage,
        evidenceAccess,
        requiredExtensions);
  }

  /**
   * Builds {@link TrustPolicy} objects; unset members are absent and reported exactly like missing
   * JSON members.
   */
  public static final class Builder {
    private @Nullable String id;
    private @Nullable String version;
    private @Nullable List<TrustedIssuer> trustedIssuers;
    private @Nullable List<ArtifactRef> allowedMethods;
    private @Nullable Long maxAssessmentAgeSeconds;
    private @Nullable List<CoverageKind> allowedCoverage;
    private @Nullable EvidenceAccess evidenceAccess;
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
     * Sets {@code version}.
     *
     * @param version the value, {@code null} for absent
     * @return this builder
     */
    public Builder version(@Nullable String version) {
      this.version = version;
      return this;
    }

    /**
     * Sets {@code trustedIssuers}.
     *
     * @param trustedIssuers the value, {@code null} for absent
     * @return this builder
     */
    public Builder trustedIssuers(@Nullable List<TrustedIssuer> trustedIssuers) {
      this.trustedIssuers = trustedIssuers;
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
    public Validation<TrustPolicy> build() {
      return read(
          ArtifactWriter.trustPolicy(
              id,
              version,
              trustedIssuers,
              allowedMethods,
              maxAssessmentAgeSeconds,
              allowedCoverage,
              evidenceAccess,
              requiredExtensions));
    }
  }
}
