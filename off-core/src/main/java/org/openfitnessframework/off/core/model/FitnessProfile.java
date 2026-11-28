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
import org.openfitnessframework.off.core.model.internal.ProfileReader;
import org.openfitnessframework.off.core.model.internal.ReportReader;

/**
 * A fitness profile (OFF 0.3 §5.1).
 *
 * <p>{@code specVersion} and {@code type} are fixed and not stored. Extension members ({@code
 * acceptance}, {@code advisory}) never occur in a valid profile, as off-core supports no extension
 * (§2.2).
 *
 * <p>Violation codes of {@link #read} and {@link Builder#build}: {@code WRONG_JSON_TYPE}, {@code
 * MISSING_MEMBER}, {@code UNKNOWN_MEMBER}, {@code SPEC_VERSION_MISMATCH}, {@code
 * INVALID_ENUM_VALUE} (also for another {@code type}), {@code INVALID_VALUE}, {@code INVALID_URI},
 * {@code EMPTY_ARRAY}, {@code DUPLICATE_LOCAL_ID}, {@code DUPLICATE_ENTRY}, {@code NOT_AN_INTEGER},
 * {@code INTEGER_OUT_OF_RANGE}, {@code UNSUPPORTED_EXTENSION}, {@code UNDECLARED_EXTENSION}, and
 * the codes of {@link Requirement}.
 *
 * @param id the profile identity, an absolute URI
 * @param version the immutable version, non-empty
 * @param name the readable name, non-empty
 * @param purpose the purpose
 * @param requirements the requirements, at least one, unique IDs
 * @param requiredExtensions the extension declarations; {@code null} if absent, otherwise non-empty
 * @param classification optional informational metadata, a free JSON object
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §5.1</a>
 */
public record FitnessProfile(
    String id,
    String version,
    String name,
    Purpose purpose,
    List<Requirement> requirements,
    @Nullable List<String> requiredExtensions,
    @Nullable JsonObject classification)
    implements JsonConvertible {

  /**
   * Creates the object; prefer {@link #builder()}, which returns violations instead.
   *
   * @throws IllegalArgumentException if the components break a rule of §5.1
   */
  public FitnessProfile {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(version, "version");
    Objects.requireNonNull(name, "name");
    Objects.requireNonNull(purpose, "purpose");
    requirements = List.copyOf(Objects.requireNonNull(requirements, "requirements"));
    requiredExtensions = requiredExtensions == null ? null : List.copyOf(requiredExtensions);
    ReportReader.require(
        ArtifactWriter.fitnessProfile(
            id, version, name, purpose, requirements, requiredExtensions, classification),
        ProfileReader::readProfile,
        "FitnessProfile");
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
  public static Validation<FitnessProfile> read(JsonValue json) {
    return ReportReader.read(json, ProfileReader::readProfile);
  }

  /**
   * Reads from JSON bytes with the strict reader and default limits.
   *
   * @param bytes the document bytes
   * @return the model object or all violations (reader violations if the bytes are not valid JSON)
   */
  public static Validation<FitnessProfile> read(byte[] bytes) {
    return read(bytes, JsonLimits.DEFAULTS);
  }

  /**
   * Reads from JSON bytes with the strict reader and the given limits.
   *
   * @param bytes the document bytes
   * @param limits the reader limits
   * @return the model object or all violations (reader violations if the bytes are not valid JSON)
   */
  public static Validation<FitnessProfile> read(byte[] bytes, JsonLimits limits) {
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
    return ArtifactWriter.fitnessProfile(
        id, version, name, purpose, requirements, requiredExtensions, classification);
  }

  /**
   * Builds {@link FitnessProfile} objects; unset members are absent and reported exactly like
   * missing JSON members.
   */
  public static final class Builder {
    private @Nullable String id;
    private @Nullable String version;
    private @Nullable String name;
    private @Nullable Purpose purpose;
    private @Nullable List<Requirement> requirements;
    private @Nullable List<String> requiredExtensions;
    private @Nullable JsonObject classification;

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
     * Sets {@code name}.
     *
     * @param name the value, {@code null} for absent
     * @return this builder
     */
    public Builder name(@Nullable String name) {
      this.name = name;
      return this;
    }

    /**
     * Sets {@code purpose}.
     *
     * @param purpose the value, {@code null} for absent
     * @return this builder
     */
    public Builder purpose(@Nullable Purpose purpose) {
      this.purpose = purpose;
      return this;
    }

    /**
     * Sets {@code requirements}.
     *
     * @param requirements the value, {@code null} for absent
     * @return this builder
     */
    public Builder requirements(@Nullable List<Requirement> requirements) {
      this.requirements = requirements;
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
     * Sets {@code classification} (optional).
     *
     * @param classification the value, {@code null} for absent
     * @return this builder
     */
    public Builder classification(@Nullable JsonObject classification) {
      this.classification = classification;
      return this;
    }

    /**
     * Runs the checks of reading on the equivalent JSON.
     *
     * @return the model object or the violations
     */
    public Validation<FitnessProfile> build() {
      return read(
          ArtifactWriter.fitnessProfile(
              id, version, name, purpose, requirements, requiredExtensions, classification));
    }
  }
}
