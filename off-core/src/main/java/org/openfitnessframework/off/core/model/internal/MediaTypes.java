package org.openfitnessframework.off.core.model.internal;

/**
 * Syntax check for media types (OFF 0.3 §6.4).
 *
 * <p>Interim behaviour until <a
 * href="https://github.com/open-fitness-framework/off-specification/issues/11">off-specification#11</a>
 * is decided: {@code type "/" subtype} with RFC 6838 restricted names (a letter or digit first,
 * then letters, digits and {@code !#$&-^_.+}, at most 127 characters each), followed by RFC 9110
 * parameters {@code *( OWS ";" OWS [ token "=" ( token / quoted-string ) ] )}. Only ASCII is
 * accepted; there is no registry lookup.
 */
final class MediaTypes {

  private static final int MAX_NAME = 127;

  private MediaTypes() {}

  /**
   * Tells whether a string is a syntactically valid media type.
   *
   * @param s the string
   * @return {@code true} if valid
   */
  static boolean isValid(String s) {
    int i = restrictedName(s, 0);
    if (i < 0 || i >= s.length() || s.charAt(i) != '/') {
      return false;
    }
    i = restrictedName(s, i + 1);
    if (i < 0) {
      return false;
    }
    int n = s.length();
    while (i < n) {
      i = skipOws(s, i);
      if (i >= n || s.charAt(i) != ';') {
        return false;
      }
      i = skipOws(s, i + 1);
      if (i < n && s.charAt(i) != ';') {
        i = parameter(s, i);
        if (i < 0) {
          return false;
        }
      }
    }
    return true;
  }

  /** Returns the index after a restricted name starting at {@code start}, or -1. */
  private static int restrictedName(String s, int start) {
    if (start >= s.length() || !isAlnum(s.charAt(start))) {
      return -1;
    }
    int i = start + 1;
    while (i < s.length() && isRestrictedNameChar(s.charAt(i))) {
      i++;
    }
    return i - start > MAX_NAME ? -1 : i;
  }

  /** Returns the index after {@code token "=" ( token / quoted-string )}, or -1. */
  private static int parameter(String s, int start) {
    int i = token(s, start);
    if (i < 0 || i >= s.length() || s.charAt(i) != '=') {
      return -1;
    }
    i++;
    if (i < s.length() && s.charAt(i) == '"') {
      return quotedString(s, i);
    }
    return token(s, i);
  }

  private static int token(String s, int start) {
    int i = start;
    while (i < s.length() && isTchar(s.charAt(i))) {
      i++;
    }
    return i == start ? -1 : i;
  }

  private static int quotedString(String s, int start) {
    int i = start + 1;
    while (i < s.length()) {
      char c = s.charAt(i);
      if (c == '"') {
        return i + 1;
      }
      if (c == '\\') {
        if (i + 1 >= s.length() || !isQuotedPairChar(s.charAt(i + 1))) {
          return -1;
        }
        i += 2;
      } else if (isQdtext(c)) {
        i++;
      } else {
        return -1;
      }
    }
    return -1;
  }

  private static int skipOws(String s, int start) {
    int i = start;
    while (i < s.length() && (s.charAt(i) == ' ' || s.charAt(i) == '\t')) {
      i++;
    }
    return i;
  }

  private static boolean isAlnum(char c) {
    return (c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9');
  }

  private static boolean isRestrictedNameChar(char c) {
    return isAlnum(c) || "!#$&-^_.+".indexOf(c) >= 0;
  }

  private static boolean isTchar(char c) {
    return isAlnum(c) || "!#$%&'*+-.^_`|~".indexOf(c) >= 0;
  }

  private static boolean isQdtext(char c) {
    return c == '\t'
        || c == ' '
        || c == 0x21
        || (c >= 0x23 && c <= 0x5B)
        || (c >= 0x5D && c <= 0x7E);
  }

  private static boolean isQuotedPairChar(char c) {
    return c == '\t' || (c >= 0x20 && c <= 0x7E);
  }
}
