package org.openfitnessframework.off.core.model;

import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.json.JsonConvertible;
import org.openfitnessframework.off.core.json.JsonObject;
import org.openfitnessframework.off.core.json.JsonValue;
import org.openfitnessframework.off.core.model.internal.ReportReader;
import org.openfitnessframework.off.core.model.internal.ReportWriter;

/**
 * A supporting evidence item of a report (OFF 0.3 §6.4).
 *
 * <p>Violation codes of {@link #read} and {@link Builder#build}: {@code WRONG_JSON_TYPE}, {@code
 * MISSING_MEMBER}, {@code UNKNOWN_MEMBER}, {@code INVALID_LOCAL_ID}, {@code INVALID_URI}, {@code
 * HTTPS_REQUIRED}, {@code INVALID_DIGEST}, {@code INVALID_MEDIA_TYPE}, {@code INVALID_ENUM_VALUE}.
 *
 * @param id local identifier, unique among the evidence items of the report
 * @param resource the pinned artifact
 * @param href HTTPS retrieval location
 * @param mediaType media type {@code type/subtype} with optional parameters (syntax only, interim
 *     behaviour of off-specification#11)
 * @param role the role
 * @param description optional human-readable description
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §6.4</a>
 */
public record EvidenceItem(
    String id,
    ArtifactRef resource,
    String href,
    String mediaType,
    EvidenceRole role,
    @Nullable String description)
    implements JsonConvertible {

  /**
   * Creates the object; prefer {@link #builder()}, which returns violations instead.
   *
   * @throws IllegalArgumentException if the components break a rule of §6.4
   */
  public EvidenceItem {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(resource, "resource");
    Objects.requireNonNull(href, "href");
    Objects.requireNonNull(mediaType, "mediaType");
    Objects.requireNonNull(role, "role");
    ReportReader.require(
        ReportWriter.evidenceItem(id, resource, href, mediaType, role, description),
        ReportReader::readEvidenceItem,
        "EvidenceItem");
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
  public static Validation<EvidenceItem> read(JsonValue json) {
    return ReportReader.read(json, ReportReader::readEvidenceItem);
  }

  /**
   * Converts this object to a JSON tree.
   *
   * @return the JSON object
   */
  @Override
  public JsonObject toJson() {
    return ReportWriter.evidenceItem(id, resource, href, mediaType, role, description);
  }

  /**
   * Builds a {@link EvidenceItem}; unset members are absent and reported exactly like missing JSON
   * members.
   */
  public static final class Builder {
    private @Nullable String id;
    private @Nullable ArtifactRef resource;
    private @Nullable String href;
    private @Nullable String mediaType;
    private @Nullable EvidenceRole role;
    private @Nullable String description;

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
     * Sets {@code resource}.
     *
     * @param resource the value, {@code null} for absent
     * @return this builder
     */
    public Builder resource(@Nullable ArtifactRef resource) {
      this.resource = resource;
      return this;
    }

    /**
     * Sets {@code href}.
     *
     * @param href the value, {@code null} for absent
     * @return this builder
     */
    public Builder href(@Nullable String href) {
      this.href = href;
      return this;
    }

    /**
     * Sets {@code mediaType}.
     *
     * @param mediaType the value, {@code null} for absent
     * @return this builder
     */
    public Builder mediaType(@Nullable String mediaType) {
      this.mediaType = mediaType;
      return this;
    }

    /**
     * Sets {@code role}.
     *
     * @param role the value, {@code null} for absent
     * @return this builder
     */
    public Builder role(@Nullable EvidenceRole role) {
      this.role = role;
      return this;
    }

    /**
     * Sets {@code description} (optional).
     *
     * @param description the value, {@code null} for absent
     * @return this builder
     */
    public Builder description(@Nullable String description) {
      this.description = description;
      return this;
    }

    /**
     * Runs the checks of reading on the equivalent JSON.
     *
     * @return the model object or the violations
     */
    public Validation<EvidenceItem> build() {
      return read(ReportWriter.evidenceItem(id, resource, href, mediaType, role, description));
    }
  }
}
