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
 * A reference to pinned content (OFF 0.3 §4.3): exactly {@code id} (absolute URI) and {@code
 * digest}.
 *
 * <p>Violation codes of {@link #read} and {@link #of}: {@code WRONG_JSON_TYPE}, {@code
 * MISSING_MEMBER}, {@code UNKNOWN_MEMBER}, {@code INVALID_URI}, {@code INVALID_DIGEST}.
 *
 * @param id the identifier, an absolute URI
 * @param digest the digest of the referenced bytes
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §4.3</a>
 */
public record ArtifactRef(String id, Digest digest) implements JsonConvertible {

  /**
   * Creates a reference; prefer {@link #of}, which returns violations instead.
   *
   * @throws IllegalArgumentException if the reference breaks a rule of §4.3
   */
  public ArtifactRef {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(digest, "digest");
    ReportReader.require(
        ReportWriter.artifactRef(id, digest), ReportReader::readArtifactRef, "ArtifactRef");
  }

  /**
   * Builds a reference with the checks of reading.
   *
   * @param id the identifier ({@code null} = absent)
   * @param digest the digest ({@code null} = absent)
   * @return the reference or the violations
   */
  public static Validation<ArtifactRef> of(@Nullable String id, @Nullable Digest digest) {
    return read(ReportWriter.artifactRef(id, digest));
  }

  /**
   * Reads an {@code ArtifactRef}; pointers are relative to it.
   *
   * @param json the JSON value
   * @return the reference or all violations
   */
  public static Validation<ArtifactRef> read(JsonValue json) {
    return ReportReader.read(json, ReportReader::readArtifactRef);
  }

  /**
   * Converts this reference to a JSON tree.
   *
   * @return the JSON object
   */
  @Override
  public JsonObject toJson() {
    return ReportWriter.artifactRef(id, digest);
  }
}
