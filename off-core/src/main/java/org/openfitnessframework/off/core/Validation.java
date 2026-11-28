package org.openfitnessframework.off.core;

import java.util.List;
import java.util.Objects;
import java.util.function.Function;

/**
 * The result of parsing or checking input: either a value or a non-empty list of {@link
 * Violation}s.
 *
 * <p>Checks of off-core never throw for invalid input; they return an {@link Invalid} result. The
 * violations are in document order, and at the same place ordered by code name.
 *
 * @param <T> the type of the value
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §4.1</a>
 */
public sealed interface Validation<T> {

  /**
   * Creates a valid result.
   *
   * @param value the value
   * @param <T> the type of the value
   * @return the valid result
   */
  static <T> Validation<T> valid(T value) {
    return new Valid<>(value);
  }

  /**
   * Creates an invalid result.
   *
   * @param violations the violations, at least one
   * @param <T> the type of the missing value
   * @return the invalid result
   * @throws IllegalArgumentException if the list is empty
   */
  static <T> Validation<T> invalid(List<Violation> violations) {
    return new Invalid<>(violations);
  }

  /**
   * Creates an invalid result with one violation.
   *
   * @param violation the violation
   * @param <T> the type of the missing value
   * @return the invalid result
   */
  static <T> Validation<T> invalid(Violation violation) {
    return new Invalid<>(List.of(violation));
  }

  /**
   * Tells whether this result holds a value.
   *
   * @return {@code true} for a valid result
   */
  boolean isValid();

  /**
   * Returns the value.
   *
   * @return the value
   * @throws IllegalStateException if the result is invalid
   */
  T value();

  /**
   * Returns the violations.
   *
   * @return the violations, empty for a valid result
   */
  List<Violation> violations();

  /**
   * Transforms the value of a valid result; an invalid result keeps its violations.
   *
   * @param mapper the transformation
   * @param <R> the new value type
   * @return the transformed result
   */
  <R> Validation<R> map(Function<? super T, ? extends R> mapper);

  /**
   * A valid result.
   *
   * @param value the value
   * @param <T> the type of the value
   */
  record Valid<T>(T value) implements Validation<T> {

    /** Creates a valid result. */
    public Valid {
      Objects.requireNonNull(value, "value");
    }

    @Override
    public boolean isValid() {
      return true;
    }

    @Override
    public List<Violation> violations() {
      return List.of();
    }

    @Override
    public <R> Validation<R> map(Function<? super T, ? extends R> mapper) {
      return new Valid<>(mapper.apply(value));
    }
  }

  /**
   * An invalid result.
   *
   * @param violations the violations, at least one, in document order
   * @param <T> the type of the missing value
   */
  record Invalid<T>(List<Violation> violations) implements Validation<T> {

    /**
     * Creates an invalid result.
     *
     * @throws IllegalArgumentException if the list is empty
     */
    public Invalid {
      violations = List.copyOf(violations);
      if (violations.isEmpty()) {
        throw new IllegalArgumentException("an invalid result needs at least one violation");
      }
    }

    @Override
    public boolean isValid() {
      return false;
    }

    @Override
    public T value() {
      throw new IllegalStateException("invalid result has no value: " + violations);
    }

    @Override
    public <R> Validation<R> map(Function<? super T, ? extends R> mapper) {
      return new Invalid<>(violations);
    }
  }
}
