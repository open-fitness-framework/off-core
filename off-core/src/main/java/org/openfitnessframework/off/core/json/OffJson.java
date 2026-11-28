package org.openfitnessframework.off.core.json;

import java.util.Objects;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.json.internal.StrictJsonReader;

/**
 * Strict reader for OFF JSON bytes (OFF 0.3 §4.1).
 *
 * <p>Accepts exactly RFC 8259 JSON in UTF-8 without byte order mark and returns a tree in which
 * numbers keep their exact text and strings their exact code points. Reading stops at the first
 * syntax, encoding or limit error, which is then the only violation. Duplicate member names do not
 * stop reading; every duplicate is reported.
 *
 * <p>Violation codes:
 *
 * <ul>
 *   <li>{@code JSON_SYNTAX}: not JSON (comments, single quotes, unquoted names, trailing commas,
 *       {@code NaN}, {@code Infinity}, leading zeros, leading {@code +}, unescaped control
 *       characters, content after the top-level value, empty input)
 *   <li>{@code INVALID_ENCODING}: invalid UTF-8, UTF-8 byte order mark, UTF-16/UTF-32, lone
 *       surrogates (raw or escaped)
 *   <li>{@code DUPLICATE_MEMBER}: a member name occurs again in the same object (compared after
 *       unescaping); pointer of the later occurrence
 *   <li>{@code RESOURCE_LIMIT}: a {@link JsonLimits} limit is exceeded
 * </ul>
 *
 * <p>A top-level scalar is accepted; whether an object is required is up to the caller.
 *
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §4.1</a>
 */
public final class OffJson {

  private OffJson() {}

  /**
   * Reads JSON bytes with the {@link JsonLimits#DEFAULTS default limits}.
   *
   * @param bytes the document bytes; not modified
   * @return the JSON tree or the violations
   */
  public static Validation<JsonValue> parse(byte[] bytes) {
    return parse(bytes, JsonLimits.DEFAULTS);
  }

  /**
   * Reads JSON bytes with caller-defined limits.
   *
   * @param bytes the document bytes; not modified
   * @param limits the limits to enforce
   * @return the JSON tree or the violations
   */
  public static Validation<JsonValue> parse(byte[] bytes, JsonLimits limits) {
    Objects.requireNonNull(bytes, "bytes");
    Objects.requireNonNull(limits, "limits");
    return new StrictJsonReader(bytes, limits).read();
  }
}
