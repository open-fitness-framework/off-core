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
 * A public P-256 key as JWK (OFF 0.3 §8.2): exactly {@code kty} {@code EC}, {@code crv} {@code
 * P-256}, {@code x} and {@code y}.
 *
 * <p>{@code kty} and {@code crv} are fixed and not stored. The point (x, y) lies on P-256.
 *
 * <p>Violation codes of {@link #read} and {@link #of}: {@code WRONG_JSON_TYPE}, {@code
 * MISSING_MEMBER}, {@code UNKNOWN_MEMBER}, {@code INVALID_KEY} (wrong {@code kty} or {@code crv},
 * malformed coordinates, a point not on the curve, or a private component {@code d}).
 *
 * @param x the x coordinate, base64url without padding, 32 bytes
 * @param y the y coordinate, base64url without padding, 32 bytes
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §8.2</a>
 */
public record PublicKeyJwk(String x, String y) implements JsonConvertible {

  /**
   * Creates the object; prefer {@link #of}, which returns violations instead.
   *
   * @throws IllegalArgumentException if the components break a rule of §8.2
   */
  public PublicKeyJwk {
    Objects.requireNonNull(x, "x");
    Objects.requireNonNull(y, "y");
    ReportReader.require(ArtifactWriter.publicKeyJwk(x, y), PolicyReader::readJwk, "PublicKeyJwk");
  }

  /**
   * Builds the object with the checks of reading.
   *
   * @param x the x ({@code null} = absent)
   * @param y the y ({@code null} = absent)
   * @return the object or the violations
   */
  public static Validation<PublicKeyJwk> of(@Nullable String x, @Nullable String y) {
    return read(ArtifactWriter.publicKeyJwk(x, y));
  }

  /**
   * Reads the JSON form; pointers are relative to it.
   *
   * @param json the JSON value
   * @return the model object or all violations
   */
  public static Validation<PublicKeyJwk> read(JsonValue json) {
    return ReportReader.read(json, PolicyReader::readJwk);
  }

  /**
   * Converts this object to a JSON tree.
   *
   * @return the JSON object
   */
  @Override
  public JsonObject toJson() {
    return ArtifactWriter.publicKeyJwk(x, y);
  }
}
