package org.openfitnessframework.off.core;

import java.util.Comparator;
import java.util.Objects;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * One rule violation found while parsing or checking OFF input.
 *
 * <p>Tests and programs act on {@link #code()} and {@link #pointer()}; the {@link #message()} is
 * English text for humans and may change.
 *
 * @param code the off-core violation code
 * @param pointer JSON Pointer (RFC 6901) to the offending value, {@code ""} for the document
 * @param message English description for humans
 * @param position position in the input bytes; only set for syntax, encoding and limit errors of
 *     the JSON reader, otherwise {@code null}
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §4.1</a>
 */
public record Violation(
    ViolationCode code, String pointer, String message, @Nullable SourcePosition position) {

  /** Orders violations at the same place by code name. */
  public static final Comparator<Violation> BY_CODE =
      Comparator.comparing((Violation v) -> v.code().name());

  /**
   * Creates a violation.
   *
   * @throws NullPointerException if code, pointer or message is {@code null}
   * @throws IllegalArgumentException if the pointer is neither empty nor starts with {@code /}
   */
  public Violation {
    Objects.requireNonNull(code, "code");
    Objects.requireNonNull(pointer, "pointer");
    Objects.requireNonNull(message, "message");
    if (!pointer.isEmpty() && pointer.charAt(0) != '/') {
      throw new IllegalArgumentException("not a JSON Pointer: " + pointer);
    }
  }

  /**
   * Creates a violation without a source position.
   *
   * @param code the off-core violation code
   * @param pointer JSON Pointer to the offending value
   * @param message English description for humans
   */
  public Violation(ViolationCode code, String pointer, String message) {
    this(code, pointer, message, null);
  }

  /**
   * Returns the position in the input bytes, if known.
   *
   * @return the position, or empty for violations not found by the JSON reader
   */
  public Optional<SourcePosition> sourcePosition() {
    return Optional.ofNullable(position);
  }
}
