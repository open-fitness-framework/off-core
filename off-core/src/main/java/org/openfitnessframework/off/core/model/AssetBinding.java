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
 * A data asset binding (OFF 0.3 §4.4), used as {@code subject} of a report body.
 *
 * <p>Violation codes of {@link #read} and {@link Builder#build}: {@code WRONG_JSON_TYPE}, {@code
 * MISSING_MEMBER}, {@code UNKNOWN_MEMBER}, {@code INVALID_URI}, {@code INVALID_ENUM_VALUE}, {@code
 * INVALID_DIGEST}.
 *
 * @param assetId identity of the logical asset, an absolute URI
 * @param representationId identity of the representation assessed, an absolute URI
 * @param snapshotId identity of the immutable state, an absolute URI
 * @param digestKind whether the digest covers one content object or a manifest
 * @param digest the digest over the content object or manifest
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §4.4</a>
 */
public record AssetBinding(
    String assetId,
    String representationId,
    String snapshotId,
    DigestKind digestKind,
    Digest digest)
    implements JsonConvertible {

  /**
   * Creates a binding; prefer {@link #builder()}, which returns violations instead.
   *
   * @throws IllegalArgumentException if the binding breaks a rule of §4.4
   */
  public AssetBinding {
    Objects.requireNonNull(assetId, "assetId");
    Objects.requireNonNull(representationId, "representationId");
    Objects.requireNonNull(snapshotId, "snapshotId");
    Objects.requireNonNull(digestKind, "digestKind");
    Objects.requireNonNull(digest, "digest");
    ReportReader.require(
        ReportWriter.assetBinding(assetId, representationId, snapshotId, digestKind, digest),
        ReportReader::readAssetBinding,
        "AssetBinding");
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
   * Reads an asset binding; pointers are relative to it.
   *
   * @param json the JSON value
   * @return the binding or all violations
   */
  public static Validation<AssetBinding> read(JsonValue json) {
    return ReportReader.read(json, ReportReader::readAssetBinding);
  }

  /**
   * Converts this binding to a JSON tree.
   *
   * @return the JSON object
   */
  @Override
  public JsonObject toJson() {
    return ReportWriter.assetBinding(assetId, representationId, snapshotId, digestKind, digest);
  }

  /** Builds an {@link AssetBinding}; unset members are absent and reported as missing. */
  public static final class Builder {
    private @Nullable String assetId;
    private @Nullable String representationId;
    private @Nullable String snapshotId;
    private @Nullable DigestKind digestKind;
    private @Nullable Digest digest;

    private Builder() {}

    /**
     * Sets {@code assetId}.
     *
     * @param assetId the value
     * @return this builder
     */
    public Builder assetId(@Nullable String assetId) {
      this.assetId = assetId;
      return this;
    }

    /**
     * Sets {@code representationId}.
     *
     * @param representationId the value
     * @return this builder
     */
    public Builder representationId(@Nullable String representationId) {
      this.representationId = representationId;
      return this;
    }

    /**
     * Sets {@code snapshotId}.
     *
     * @param snapshotId the value
     * @return this builder
     */
    public Builder snapshotId(@Nullable String snapshotId) {
      this.snapshotId = snapshotId;
      return this;
    }

    /**
     * Sets {@code digestKind}.
     *
     * @param digestKind the value
     * @return this builder
     */
    public Builder digestKind(@Nullable DigestKind digestKind) {
      this.digestKind = digestKind;
      return this;
    }

    /**
     * Sets {@code digest}.
     *
     * @param digest the value
     * @return this builder
     */
    public Builder digest(@Nullable Digest digest) {
      this.digest = digest;
      return this;
    }

    /**
     * Runs the checks of reading on the equivalent JSON.
     *
     * @return the binding or the violations
     */
    public Validation<AssetBinding> build() {
      return read(
          ReportWriter.assetBinding(assetId, representationId, snapshotId, digestKind, digest));
    }
  }
}
