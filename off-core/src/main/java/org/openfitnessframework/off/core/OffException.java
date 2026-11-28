package org.openfitnessframework.off.core;

import java.io.IOException;
import java.util.Objects;

/**
 * An I/O failure of an artifact resolver, for example an unreadable index file or a file that
 * cannot be read while resolving.
 *
 * <p>off-core throws this unchecked exception only for resolver I/O. Invalid input is never an
 * exception; it is reported as {@link Validation} or as a resolution result.
 *
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §4.3</a>
 */
public final class OffException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  /**
   * Creates an exception for a failed I/O operation.
   *
   * @param message what failed, in English
   * @param cause the I/O failure
   */
  public OffException(String message, IOException cause) {
    super(Objects.requireNonNull(message, "message"), Objects.requireNonNull(cause, "cause"));
  }
}
