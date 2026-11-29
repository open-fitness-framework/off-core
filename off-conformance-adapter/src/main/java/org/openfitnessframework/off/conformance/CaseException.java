package org.openfitnessframework.off.conformance;

import java.util.List;
import org.openfitnessframework.off.core.Violation;

/** A usage error or invalid case content: a harness failure with exit code 2 (AC-3). */
final class CaseException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  CaseException(String message) {
    super(message);
  }

  /** A message followed by one line per violation: code, pointer and message. */
  static CaseException of(String message, List<Violation> violations) {
    StringBuilder text = new StringBuilder(message);
    for (Violation v : violations) {
      text.append(System.lineSeparator())
          .append("  ")
          .append(v.code())
          .append(" at \"")
          .append(v.pointer())
          .append("\": ")
          .append(v.message());
    }
    return new CaseException(text.toString());
  }
}
