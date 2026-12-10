package org.openfitnessframework.off.core.eval;

import java.util.HexFormat;
import java.util.Objects;

/**
 * The rules of a valid evidence-set statement (PROJ-19): the line a caller of {@link Evaluator}
 * passes in place of {@link Evaluator#SUBMITTED_ONLY}.
 *
 * <p>A valid statement is not empty, has at least one character without the Unicode property
 * White_Space, and contains no line terminator (U+000A, U+000D, U+0085, U+2028, U+2029), no other
 * control character (general category Cc) and no lone surrogate. Nothing else is checked: the
 * statement is written verbatim.
 */
final class EvidenceSetStatement {

  private EvidenceSetStatement() {}

  /**
   * Checks a statement.
   *
   * @param statement the statement
   * @return the statement, unchanged
   * @throws NullPointerException if {@code statement} is {@code null}
   * @throws IllegalArgumentException if the statement breaks a rule; the message names the rule
   *     and, except for an empty or whitespace-only statement, the index of the first offending
   *     character in UTF-16 code units
   */
  static String require(String statement) {
    Objects.requireNonNull(statement, "statement");
    if (statement.isEmpty()) {
      throw new IllegalArgumentException("evidence-set statement must not be empty");
    }
    boolean onlyWhiteSpace = true;
    int length = statement.length();
    for (int i = 0; i < length; i++) {
      char c = statement.charAt(i);
      if (isLineTerminator(c)) {
        throw offending("must not contain a line terminator", c, i);
      }
      if (Character.getType(c) == Character.CONTROL) {
        throw offending("must not contain a control character", c, i);
      }
      if (Character.isHighSurrogate(c)) {
        if (i + 1 < length && Character.isLowSurrogate(statement.charAt(i + 1))) {
          onlyWhiteSpace = false;
          i++; // a valid surrogate pair
          continue;
        }
        throw offending("must not contain a lone surrogate", c, i);
      }
      if (Character.isLowSurrogate(c)) {
        throw offending("must not contain a lone surrogate", c, i);
      }
      onlyWhiteSpace &= isWhiteSpace(c);
    }
    if (onlyWhiteSpace) {
      throw new IllegalArgumentException(
          "evidence-set statement must contain a character that is not white space");
    }
    return statement;
  }

  private static IllegalArgumentException offending(String rule, char c, int index) {
    return new IllegalArgumentException(
        "evidence-set statement "
            + rule
            + " (U+"
            + HexFormat.of().withUpperCase().toHexDigits(c)
            + " at index "
            + index
            + ")");
  }

  private static boolean isLineTerminator(char c) {
    return c == '\n' || c == '\r' || c == '\u0085' || c == '\u2028' || c == '\u2029';
  }

  /**
   * Whether a character that is neither a control character nor a line terminator nor a surrogate
   * has the Unicode property White_Space (PropList.txt). The other White_Space characters (U+0009
   * to U+000D, U+0085, U+2028, U+2029) are rejected before this check.
   */
  private static boolean isWhiteSpace(char c) {
    return c == ' '
        || c == '\u00A0'
        || c == '\u1680'
        || (c >= '\u2000' && c <= '\u200A')
        || c == '\u202F'
        || c == '\u205F'
        || c == '\u3000';
  }
}
