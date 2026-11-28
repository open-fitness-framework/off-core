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
import org.openfitnessframework.off.core.model.internal.ReportReader;
import org.openfitnessframework.off.core.model.internal.ReportWriter;

/**
 * The report body {@code offReport} of a fitness report credential (OFF 0.3 §6.2).
 *
 * <p>{@code specVersion} is always {@value org.openfitnessframework.off.core.OffCore#SPEC_VERSION}
 * and not stored. {@code requiredExtensions} is omitted when no extension is needed and, when
 * present, non-empty (§4.1, decided in off-specification#11); a valid report never declares an
 * extension, as off-core supports none (§2.2), so it is always {@code null} in a valid model.
 *
 * <p>Violation codes of {@link #read} and {@link Builder#build}: {@code WRONG_JSON_TYPE}, {@code
 * MISSING_MEMBER}, {@code UNKNOWN_MEMBER}, {@code SPEC_VERSION_MISMATCH}, {@code
 * INVALID_TIMESTAMP}, {@code EMPTY_ARRAY}, {@code DUPLICATE_LOCAL_ID}, {@code
 * UNRESOLVED_EVIDENCE_REF}, {@code UNSUPPORTED_EXTENSION}, {@code DUPLICATE_EXTENSION}, {@code
 * UNDECLARED_EXTENSION}, {@code INVALID_URI}, {@code HTTPS_REQUIRED}, {@code FRAGMENT_NOT_ALLOWED},
 * and the codes of the contained objects ({@link AssetBinding}, {@link Scope}, {@link Coverage},
 * {@link Assessment}, {@link AssertionRecord}, {@link EvidenceItem}).
 *
 * @param subject the asset binding
 * @param scope the scope, always whole
 * @param coverage the coverage, always complete
 * @param issuedAt the issuance time
 * @param assessment the assessment
 * @param assertions the records, at least one
 * @param evidence the evidence items, may be empty
 * @param requiredExtensions the extension declarations; {@code null} if absent, otherwise non-empty
 * @param corrects optional {@code id} of an earlier report this report corrects, an HTTPS URI
 *     without fragment
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §6.2</a>
 */
public record FitnessReport(
    AssetBinding subject,
    Scope scope,
    Coverage coverage,
    Instant issuedAt,
    Assessment assessment,
    List<AssertionRecord> assertions,
    List<EvidenceItem> evidence,
    @Nullable List<String> requiredExtensions,
    @Nullable String corrects)
    implements JsonConvertible {

  /**
   * Creates the object; prefer {@link #builder()}, which returns violations instead.
   *
   * @throws IllegalArgumentException if the components break a rule of §6.2
   */
  public FitnessReport {
    Objects.requireNonNull(subject, "subject");
    Objects.requireNonNull(scope, "scope");
    Objects.requireNonNull(coverage, "coverage");
    Objects.requireNonNull(issuedAt, "issuedAt");
    Objects.requireNonNull(assessment, "assessment");
    assertions = List.copyOf(Objects.requireNonNull(assertions, "assertions"));
    evidence = List.copyOf(Objects.requireNonNull(evidence, "evidence"));
    requiredExtensions = requiredExtensions == null ? null : List.copyOf(requiredExtensions);
    ReportReader.require(
        ReportWriter.report(
            subject,
            scope,
            coverage,
            issuedAt,
            assessment,
            assertions,
            evidence,
            requiredExtensions,
            corrects),
        ReportReader::readReport,
        "FitnessReport");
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
  public static Validation<FitnessReport> read(JsonValue json) {
    return ReportReader.read(json, ReportReader::readReport);
  }

  /**
   * Reads a report body from JSON bytes with the strict reader and default limits.
   *
   * @param bytes the document bytes
   * @return the report or all violations (reader violations if the bytes are not valid JSON)
   */
  public static Validation<FitnessReport> read(byte[] bytes) {
    return read(bytes, JsonLimits.DEFAULTS);
  }

  /**
   * Reads a report body from JSON bytes with the strict reader and the given limits.
   *
   * @param bytes the document bytes
   * @param limits the reader limits
   * @return the report or all violations (reader violations if the bytes are not valid JSON)
   */
  public static Validation<FitnessReport> read(byte[] bytes, JsonLimits limits) {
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
    return ReportWriter.report(
        subject,
        scope,
        coverage,
        issuedAt,
        assessment,
        assertions,
        evidence,
        requiredExtensions,
        corrects);
  }

  /**
   * Builds a {@link FitnessReport}; unset members are absent and reported exactly like missing JSON
   * members.
   */
  public static final class Builder {
    private @Nullable AssetBinding subject;
    private @Nullable Scope scope;
    private @Nullable Coverage coverage;
    private @Nullable Instant issuedAt;
    private @Nullable Assessment assessment;
    private @Nullable List<AssertionRecord> assertions;
    private @Nullable List<EvidenceItem> evidence;
    private @Nullable List<String> requiredExtensions;
    private @Nullable String corrects;

    private Builder() {}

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
     * Sets {@code coverage}.
     *
     * @param coverage the value, {@code null} for absent
     * @return this builder
     */
    public Builder coverage(@Nullable Coverage coverage) {
      this.coverage = coverage;
      return this;
    }

    /**
     * Sets {@code issuedAt}.
     *
     * @param issuedAt the value, {@code null} for absent
     * @return this builder
     */
    public Builder issuedAt(@Nullable Instant issuedAt) {
      this.issuedAt = issuedAt;
      return this;
    }

    /**
     * Sets {@code assessment}.
     *
     * @param assessment the value, {@code null} for absent
     * @return this builder
     */
    public Builder assessment(@Nullable Assessment assessment) {
      this.assessment = assessment;
      return this;
    }

    /**
     * Sets {@code assertions}.
     *
     * @param assertions the value, {@code null} for absent
     * @return this builder
     */
    public Builder assertions(@Nullable List<AssertionRecord> assertions) {
      this.assertions = assertions;
      return this;
    }

    /**
     * Sets {@code evidence}.
     *
     * @param evidence the value, {@code null} for absent
     * @return this builder
     */
    public Builder evidence(@Nullable List<EvidenceItem> evidence) {
      this.evidence = evidence;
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
     * Sets {@code corrects} (optional).
     *
     * @param corrects the value, {@code null} for absent
     * @return this builder
     */
    public Builder corrects(@Nullable String corrects) {
      this.corrects = corrects;
      return this;
    }

    /**
     * Runs the checks of reading on the equivalent JSON.
     *
     * @return the model object or the violations
     */
    public Validation<FitnessReport> build() {
      return read(
          ReportWriter.report(
              subject,
              scope,
              coverage,
              issuedAt,
              assessment,
              assertions,
              evidence,
              requiredExtensions,
              corrects));
    }
  }
}
