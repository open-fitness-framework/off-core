package org.openfitnessframework.off.core.eval;

import java.util.Objects;

/**
 * One reason why a report is excluded or quarantined (OFF 0.3 §10.2).
 *
 * @param code the reason code; {@link ReportReasonCode#specName()} is the code of the decision
 * @param message English text for traces; tests and callers must not parse it
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §10.2</a>
 */
public record ReportReason(ReportReasonCode code, String message) {

  /** Creates a reason. */
  public ReportReason {
    Objects.requireNonNull(code, "code");
    Objects.requireNonNull(message, "message");
  }
}
