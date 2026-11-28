package org.openfitnessframework.off.core.trust;

import java.util.Objects;

/**
 * One failed trust check (OFF 0.3 §5.3, §8.2).
 *
 * @param code the reason code; {@link TrustReasonCode#specName()} is the specification's code
 * @param message English text for traces; tests and callers must not parse it
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §5.3, §8.2</a>
 */
public record TrustReason(TrustReasonCode code, String message) {

  /** Creates a reason. */
  public TrustReason {
    Objects.requireNonNull(code, "code");
    Objects.requireNonNull(message, "message");
  }
}
