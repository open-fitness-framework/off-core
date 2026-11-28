package org.openfitnessframework.off.core.model;

import java.time.Instant;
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
 * The JWS payload of a fitness report (OFF 0.3 §6.1).
 *
 * <p>{@code @context}, {@code type} and {@code credentialSubject.type} have fixed values and are
 * not stored; {@code credentialSubject.id} is always {@code offReport.subject.snapshotId}. Reading
 * checks the structure only; signatures are verified elsewhere.
 *
 * <p>Violation codes of {@link #read} and {@link Builder#build}: {@code WRONG_JSON_TYPE}, {@code
 * MISSING_MEMBER}, {@code UNKNOWN_MEMBER}, {@code INVALID_CONTEXT}, {@code
 * INVALID_CREDENTIAL_TYPE}, {@code INVALID_URI}, {@code HTTPS_REQUIRED}, {@code
 * FRAGMENT_NOT_ALLOWED}, {@code INVALID_TIMESTAMP}, {@code VALIDITY_ORDER}, {@code
 * INVALID_ENUM_VALUE}, {@code SUBJECT_ID_MISMATCH}, {@code UNDECLARED_EXTENSION}, and the codes of
 * {@link FitnessReport}; for bytes also the reader codes of {@link OffJson}.
 *
 * @param id the report identifier, an HTTPS URI without fragment
 * @param issuer the issuer, an HTTPS URI
 * @param validFrom inclusive start of validity
 * @param validUntil optional exclusive end of validity, later than {@code validFrom}
 * @param offReport the report body
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §6.1</a>
 */
public record FitnessReportCredential(
    String id,
    String issuer,
    Instant validFrom,
    @Nullable Instant validUntil,
    FitnessReport offReport)
    implements JsonConvertible {

  /**
   * Creates the object; prefer {@link #builder()}, which returns violations instead.
   *
   * @throws IllegalArgumentException if the components break a rule of §6.1
   */
  public FitnessReportCredential {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(issuer, "issuer");
    Objects.requireNonNull(validFrom, "validFrom");
    Objects.requireNonNull(offReport, "offReport");
    ReportReader.require(
        ReportWriter.credential(id, issuer, validFrom, validUntil, offReport),
        ReportReader::readCredential,
        "FitnessReportCredential");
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
  public static Validation<FitnessReportCredential> read(JsonValue json) {
    return ReportReader.read(json, ReportReader::readCredential);
  }

  /**
   * Reads a credential payload from JSON bytes with the strict reader and default limits.
   *
   * @param bytes the document bytes
   * @return the credential or all violations (reader violations if the bytes are not valid JSON)
   */
  public static Validation<FitnessReportCredential> read(byte[] bytes) {
    return read(bytes, JsonLimits.DEFAULTS);
  }

  /**
   * Reads a credential payload from JSON bytes with the strict reader and the given limits.
   *
   * @param bytes the document bytes
   * @param limits the reader limits
   * @return the credential or all violations (reader violations if the bytes are not valid JSON)
   */
  public static Validation<FitnessReportCredential> read(byte[] bytes, JsonLimits limits) {
    Validation<JsonValue> tree = OffJson.parse(bytes, limits);
    return tree.isValid() ? read(tree.value()) : Validation.invalid(tree.violations());
  }

  /**
   * Returns {@code credentialSubject.id}, which equals {@code offReport.subject.snapshotId}.
   *
   * @return the credential subject identifier
   */
  public String credentialSubjectId() {
    return offReport.subject().snapshotId();
  }

  /**
   * Converts this object to a JSON tree.
   *
   * @return the JSON object
   */
  @Override
  public JsonObject toJson() {
    return ReportWriter.credential(id, issuer, validFrom, validUntil, offReport);
  }

  /**
   * Builds a {@link FitnessReportCredential}; unset members are absent and reported exactly like
   * missing JSON members.
   */
  public static final class Builder {
    private @Nullable String id;
    private @Nullable String issuer;
    private @Nullable Instant validFrom;
    private @Nullable Instant validUntil;
    private @Nullable FitnessReport offReport;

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
     * Sets {@code issuer}.
     *
     * @param issuer the value, {@code null} for absent
     * @return this builder
     */
    public Builder issuer(@Nullable String issuer) {
      this.issuer = issuer;
      return this;
    }

    /**
     * Sets {@code validFrom}.
     *
     * @param validFrom the value, {@code null} for absent
     * @return this builder
     */
    public Builder validFrom(@Nullable Instant validFrom) {
      this.validFrom = validFrom;
      return this;
    }

    /**
     * Sets {@code validUntil} (optional).
     *
     * @param validUntil the value, {@code null} for absent
     * @return this builder
     */
    public Builder validUntil(@Nullable Instant validUntil) {
      this.validUntil = validUntil;
      return this;
    }

    /**
     * Sets {@code offReport}.
     *
     * @param offReport the value, {@code null} for absent
     * @return this builder
     */
    public Builder offReport(@Nullable FitnessReport offReport) {
      this.offReport = offReport;
      return this;
    }

    /**
     * Runs the checks of reading on the equivalent JSON.
     *
     * @return the model object or the violations
     */
    public Validation<FitnessReportCredential> build() {
      return read(ReportWriter.credential(id, issuer, validFrom, validUntil, offReport));
    }
  }
}
