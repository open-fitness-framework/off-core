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
 * A digest object (OFF 0.3 §4.3): {@code algorithm} fixed to {@code sha-256} and {@code value}, 64
 * lowercase hexadecimal characters.
 *
 * <p>Only the form is checked here; computing and verifying digests is a separate step.
 *
 * <p>Violation codes of {@link #read} and {@link #of}: {@code WRONG_JSON_TYPE}, {@code
 * MISSING_MEMBER}, {@code UNKNOWN_MEMBER}, {@code INVALID_DIGEST}.
 *
 * @param algorithm the algorithm, always {@value #SHA_256}
 * @param value the digest as 64 lowercase hexadecimal characters
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §4.3</a>
 */
public record Digest(String algorithm, String value) implements JsonConvertible {

  /** The only digest algorithm of OFF 0.3. */
  public static final String SHA_256 = "sha-256";

  /**
   * Creates a digest; prefer {@link #of} or {@link #sha256}, which return violations instead.
   *
   * @throws IllegalArgumentException if the digest breaks a rule of §4.3
   */
  public Digest {
    Objects.requireNonNull(algorithm, "algorithm");
    Objects.requireNonNull(value, "value");
    ReportReader.require(ReportWriter.digest(algorithm, value), ReportReader::readDigest, "Digest");
  }

  /**
   * Builds a digest with the checks of reading.
   *
   * @param algorithm the algorithm ({@code null} = absent)
   * @param value the hexadecimal value ({@code null} = absent)
   * @return the digest or the violations
   */
  public static Validation<Digest> of(@Nullable String algorithm, @Nullable String value) {
    return read(ReportWriter.digest(algorithm, value));
  }

  /**
   * Builds a {@code sha-256} digest with the checks of reading.
   *
   * @param value the hexadecimal value
   * @return the digest or the violations
   */
  public static Validation<Digest> sha256(@Nullable String value) {
    return of(SHA_256, value);
  }

  /**
   * Reads a digest object; pointers are relative to it.
   *
   * @param json the JSON value
   * @return the digest or all violations
   */
  public static Validation<Digest> read(JsonValue json) {
    return ReportReader.read(json, ReportReader::readDigest);
  }

  /**
   * Converts this digest to a JSON tree.
   *
   * @return the JSON object
   */
  @Override
  public JsonObject toJson() {
    return ReportWriter.digest(algorithm, value);
  }
}
