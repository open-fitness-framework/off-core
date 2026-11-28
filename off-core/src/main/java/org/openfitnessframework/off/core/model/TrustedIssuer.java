package org.openfitnessframework.off.core.model;

import java.util.List;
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
 * A trusted-issuer entry of a trust policy (OFF 0.3 §8.2).
 *
 * <p>Violation codes of {@link #read} and {@link #of}: {@code WRONG_JSON_TYPE}, {@code
 * MISSING_MEMBER}, {@code UNKNOWN_MEMBER}, {@code INVALID_URI}, {@code HTTPS_REQUIRED}, {@code
 * EMPTY_ARRAY}, {@code DUPLICATE_ENTRY}, and the codes of {@link TrustedKey} and {@link
 * ArtifactRef}.
 *
 * @param issuer the HTTPS issuer identity
 * @param keys the keys, at least one
 * @param allowedDefinitions the definitions this issuer may assert, a non-empty set
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §8.2</a>
 */
public record TrustedIssuer(
    String issuer, List<TrustedKey> keys, List<ArtifactRef> allowedDefinitions)
    implements JsonConvertible {

  /**
   * Creates the object; prefer {@link #of}, which returns violations instead.
   *
   * @throws IllegalArgumentException if the components break a rule of §8.2
   */
  public TrustedIssuer {
    Objects.requireNonNull(issuer, "issuer");
    keys = List.copyOf(Objects.requireNonNull(keys, "keys"));
    allowedDefinitions =
        List.copyOf(Objects.requireNonNull(allowedDefinitions, "allowedDefinitions"));
    ReportReader.require(
        ArtifactWriter.trustedIssuer(issuer, keys, allowedDefinitions),
        PolicyReader::readIssuer,
        "TrustedIssuer");
  }

  /**
   * Builds the object with the checks of reading.
   *
   * @param issuer the issuer ({@code null} = absent)
   * @param keys the keys ({@code null} = absent)
   * @param allowedDefinitions the allowedDefinitions ({@code null} = absent)
   * @return the object or the violations
   */
  public static Validation<TrustedIssuer> of(
      @Nullable String issuer,
      @Nullable List<TrustedKey> keys,
      @Nullable List<ArtifactRef> allowedDefinitions) {
    return read(ArtifactWriter.trustedIssuer(issuer, keys, allowedDefinitions));
  }

  /**
   * Reads the JSON form; pointers are relative to it.
   *
   * @param json the JSON value
   * @return the model object or all violations
   */
  public static Validation<TrustedIssuer> read(JsonValue json) {
    return ReportReader.read(json, PolicyReader::readIssuer);
  }

  /**
   * Converts this object to a JSON tree.
   *
   * @return the JSON object
   */
  @Override
  public JsonObject toJson() {
    return ArtifactWriter.trustedIssuer(issuer, keys, allowedDefinitions);
  }
}
