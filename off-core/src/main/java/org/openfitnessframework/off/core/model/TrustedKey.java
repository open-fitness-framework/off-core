package org.openfitnessframework.off.core.model;

import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.json.JsonConvertible;
import org.openfitnessframework.off.core.json.JsonObject;
import org.openfitnessframework.off.core.json.JsonValue;
import org.openfitnessframework.off.core.model.internal.ArtifactWriter;
import org.openfitnessframework.off.core.model.internal.PolicyReader;
import org.openfitnessframework.off.core.model.internal.ReportReader;

/**
 * A pinned key of a trusted issuer (OFF 0.3 §8.2).
 *
 * <p>Violation codes of {@link #read} and {@link #of}: {@code WRONG_JSON_TYPE}, {@code
 * MISSING_MEMBER}, {@code UNKNOWN_MEMBER}, {@code INVALID_URI}, {@code HTTPS_REQUIRED}, {@code
 * INVALID_ENUM_VALUE}, and the codes of {@link PublicKeyJwk}.
 *
 * @param id the key identifier (JWS {@code kid}), an HTTPS URI, fragment allowed
 * @param algorithm the algorithm, {@code ES256}
 * @param key the public P-256 key
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §8.2</a>
 */
public record TrustedKey(String id, KeyAlgorithm algorithm, PublicKeyJwk key)
    implements JsonConvertible {

  /**
   * Creates the object; prefer {@link #of}, which returns violations instead.
   *
   * @throws IllegalArgumentException if the components break a rule of §8.2
   */
  public TrustedKey {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(algorithm, "algorithm");
    Objects.requireNonNull(key, "key");
    ReportReader.require(
        ArtifactWriter.trustedKey(id, algorithm, key), PolicyReader::readKey, "TrustedKey");
  }

  /**
   * Builds the object with the checks of reading.
   *
   * @param id the id ({@code null} = absent)
   * @param algorithm the algorithm ({@code null} = absent)
   * @param key the key ({@code null} = absent)
   * @return the object or the violations
   */
  public static Validation<TrustedKey> of(
      @Nullable String id, @Nullable KeyAlgorithm algorithm, @Nullable PublicKeyJwk key) {
    return read(ArtifactWriter.trustedKey(id, algorithm, key));
  }

  /**
   * Reads the JSON form; pointers are relative to it.
   *
   * @param json the JSON value
   * @return the model object or all violations
   */
  public static Validation<TrustedKey> read(JsonValue json) {
    return ReportReader.read(json, PolicyReader::readKey);
  }

  /**
   * Converts this object to a JSON tree.
   *
   * @return the JSON object
   */
  @Override
  public JsonObject toJson() {
    return ArtifactWriter.trustedKey(id, algorithm, key);
  }
}
