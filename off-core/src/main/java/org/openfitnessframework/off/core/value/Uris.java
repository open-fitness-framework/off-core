package org.openfitnessframework.off.core.value;

import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.Violation;
import org.openfitnessframework.off.core.ViolationCode;
import org.openfitnessframework.off.core.json.JsonString;
import org.openfitnessframework.off.core.json.JsonValue;

/**
 * Checks for absolute URIs and HTTPS URIs (OFF 0.3 §4.1).
 *
 * <p>An absolute URI is an RFC 3986 {@code URI} (scheme, hierarchical part, optional query,
 * optional fragment): ASCII only, no spaces, valid percent-encoding. Relative references ({@code
 * /path}, {@code //host/x}, {@code #frag}) are rejected. URIs are never normalized: two URIs that
 * differ in case, percent-encoding or a trailing slash are different, and the checks return the
 * value unchanged.
 *
 * <p>Interim behaviour until <a
 * href="https://github.com/open-fitness-framework/off-specification/issues/7">off-specification#7</a>
 * is decided: a fragment is allowed ({@code https://validator.example/issuer#key-1}), as Appendix A
 * of the specification uses such identifiers.
 *
 * @see <a href="https://www.rfc-editor.org/rfc/rfc3986#section-3">RFC 3986 §3</a>
 */
public final class Uris {

  private Uris() {}

  /**
   * Checks that a value is an absolute URI.
   *
   * <p>Violation code: {@code INVALID_URI}.
   *
   * @param value the value
   * @param pointer JSON Pointer of the value
   * @return the unchanged value, or the violation
   */
  public static Validation<String> checkAbsolute(String value, String pointer) {
    if (parse(value) == null) {
      return Validation.invalid(
          new Violation(
              ViolationCode.INVALID_URI, pointer, "\"" + value + "\" is not an absolute URI"));
    }
    return Validation.valid(value);
  }

  /**
   * Checks that a JSON value is a string holding an absolute URI.
   *
   * <p>Violation code: {@code INVALID_URI} (also for a non-string).
   *
   * @param value the JSON value
   * @param pointer JSON Pointer of the value
   * @return the string, or the violation
   */
  public static Validation<String> checkAbsolute(JsonValue value, String pointer) {
    if (value instanceof JsonString s) {
      return checkAbsolute(s.value(), pointer);
    }
    return Validation.invalid(
        new Violation(
            ViolationCode.INVALID_URI,
            pointer,
            "expected an absolute URI string, found " + value.jsonType()));
  }

  /**
   * Checks that a value is an HTTPS URI: an absolute URI with scheme exactly {@code https}
   * (lowercase), a non-empty host and no userinfo.
   *
   * <p>Violation codes: {@code INVALID_URI} if it is not an absolute URI at all, otherwise {@code
   * HTTPS_REQUIRED}.
   *
   * @param value the value
   * @param pointer JSON Pointer of the value
   * @return the unchanged value, or the violation
   */
  public static Validation<String> checkHttps(String value, String pointer) {
    Parsed parsed = parse(value);
    if (parsed == null) {
      return checkAbsolute(value, pointer);
    }
    String problem = null;
    if (!parsed.scheme().equals("https")) {
      problem = "scheme must be exactly https";
    } else if (parsed.host() == null || parsed.host().isEmpty()) {
      problem = "host is missing";
    } else if (parsed.userinfo()) {
      problem = "userinfo is not allowed";
    }
    if (problem != null) {
      return Validation.invalid(
          new Violation(
              ViolationCode.HTTPS_REQUIRED,
              pointer,
              "\"" + value + "\" is not an HTTPS URI: " + problem));
    }
    return Validation.valid(value);
  }

  /**
   * Checks that a JSON value is a string holding an HTTPS URI; see {@link #checkHttps(String,
   * String)}.
   *
   * <p>Violation codes: {@code INVALID_URI} (also for a non-string), {@code HTTPS_REQUIRED}.
   *
   * @param value the JSON value
   * @param pointer JSON Pointer of the value
   * @return the string, or the violation
   */
  public static Validation<String> checkHttps(JsonValue value, String pointer) {
    if (value instanceof JsonString s) {
      return checkHttps(s.value(), pointer);
    }
    return checkAbsolute(value, pointer);
  }

  /**
   * Tells whether a value is an absolute URI.
   *
   * @param value the value
   * @return {@code true} for an absolute URI
   */
  public static boolean isAbsolute(String value) {
    return parse(value) != null;
  }

  /** The parts of an absolute URI that HTTPS checks need. */
  private record Parsed(String scheme, @Nullable String host, boolean userinfo) {}

  private static @Nullable Parsed parse(String s) {
    Objects.requireNonNull(s, "value");
    for (int i = 0; i < s.length(); i++) {
      char c = s.charAt(i);
      if (c <= 0x20 || c >= 0x7F) {
        return null;
      }
    }
    int colon = s.indexOf(':');
    if (colon <= 0 || !isScheme(s.substring(0, colon))) {
      return null;
    }
    String rest = s.substring(colon + 1);
    int hash = rest.indexOf('#');
    if (hash >= 0) {
      if (!allowed(rest.substring(hash + 1), "/?")) {
        return null;
      }
      rest = rest.substring(0, hash);
    }
    int question = rest.indexOf('?');
    if (question >= 0) {
      if (!allowed(rest.substring(question + 1), "/?")) {
        return null;
      }
      rest = rest.substring(0, question);
    }
    String scheme = s.substring(0, colon);
    if (!rest.startsWith("//")) {
      return allowed(rest, "/") ? new Parsed(scheme, null, false) : null;
    }
    int slash = rest.indexOf('/', 2);
    String authority = slash < 0 ? rest.substring(2) : rest.substring(2, slash);
    String path = slash < 0 ? "" : rest.substring(slash);
    if (!allowed(path, "/")) {
      return null;
    }
    boolean userinfo = false;
    int at = authority.indexOf('@');
    if (at >= 0) {
      if (!isComponent(authority.substring(0, at), ":")) {
        return null;
      }
      userinfo = true;
      authority = authority.substring(at + 1);
    }
    String host;
    String port;
    if (authority.startsWith("[")) {
      int close = authority.indexOf(']');
      if (close < 0 || !isIpLiteral(authority.substring(1, close))) {
        return null;
      }
      host = authority.substring(0, close + 1);
      String after = authority.substring(close + 1);
      if (!after.isEmpty() && after.charAt(0) != ':') {
        return null;
      }
      port = after.isEmpty() ? "" : after.substring(1);
    } else {
      int portColon = authority.indexOf(':');
      host = portColon < 0 ? authority : authority.substring(0, portColon);
      port = portColon < 0 ? "" : authority.substring(portColon + 1);
      if (!isComponent(host, "")) {
        return null;
      }
    }
    for (int i = 0; i < port.length(); i++) {
      if (!isDigit(port.charAt(i))) {
        return null;
      }
    }
    return new Parsed(scheme, host, userinfo);
  }

  private static boolean isScheme(String scheme) {
    if (!isAlpha(scheme.charAt(0))) {
      return false;
    }
    for (int i = 1; i < scheme.length(); i++) {
      char c = scheme.charAt(i);
      if (!isAlpha(c) && !isDigit(c) && c != '+' && c != '-' && c != '.') {
        return false;
      }
    }
    return true;
  }

  /** pchar ( unreserved / pct-encoded / sub-delims / ":" / "@" ) plus the extra characters. */
  private static boolean allowed(String part, String extra) {
    return isComponent(part, ":@" + extra);
  }

  /** unreserved / pct-encoded / sub-delims plus the extra characters. */
  private static boolean isComponent(String part, String extra) {
    for (int i = 0; i < part.length(); i++) {
      char c = part.charAt(i);
      if (c == '%') {
        if (i + 2 >= part.length() || !isHex(part.charAt(i + 1)) || !isHex(part.charAt(i + 2))) {
          return false;
        }
        i += 2;
      } else if (!isUnreserved(c) && "!$&'()*+,;=".indexOf(c) < 0 && extra.indexOf(c) < 0) {
        return false;
      }
    }
    return true;
  }

  private static boolean isIpLiteral(String s) {
    if (!s.isEmpty() && (s.charAt(0) == 'v' || s.charAt(0) == 'V')) {
      int dot = s.indexOf('.');
      if (dot < 2 || dot == s.length() - 1) {
        return false;
      }
      for (int i = 1; i < dot; i++) {
        if (!isHex(s.charAt(i))) {
          return false;
        }
      }
      String tail = s.substring(dot + 1);
      for (int i = 0; i < tail.length(); i++) {
        char c = tail.charAt(i);
        if (!isUnreserved(c) && "!$&'()*+,;=:".indexOf(c) < 0) {
          return false;
        }
      }
      return true;
    }
    return isIpv6(s);
  }

  private static boolean isIpv6(String s) {
    int compressed = s.indexOf("::");
    if (compressed >= 0 && s.indexOf("::", compressed + 1) >= 0) {
      return false;
    }
    String head = compressed >= 0 ? s.substring(0, compressed) : s;
    String tail = compressed >= 0 ? s.substring(compressed + 2) : "";
    String[] headPieces = head.isEmpty() ? new String[0] : head.split(":", -1);
    String[] tailPieces = tail.isEmpty() ? new String[0] : tail.split(":", -1);
    int groups = 0;
    String[][] parts = {headPieces, tailPieces};
    int lastPart = compressed >= 0 ? 1 : 0;
    for (int p = 0; p < parts.length; p++) {
      String[] pieces = parts[p];
      for (int i = 0; i < pieces.length; i++) {
        String piece = pieces[i];
        if (p == lastPart && i == pieces.length - 1 && piece.indexOf('.') >= 0) {
          if (!isIpv4(piece)) {
            return false;
          }
          groups += 2;
        } else if (isH16(piece)) {
          groups++;
        } else {
          return false;
        }
      }
    }
    return compressed >= 0 ? groups <= 7 : groups == 8;
  }

  private static boolean isH16(String piece) {
    if (piece.isEmpty() || piece.length() > 4) {
      return false;
    }
    for (int i = 0; i < piece.length(); i++) {
      if (!isHex(piece.charAt(i))) {
        return false;
      }
    }
    return true;
  }

  private static boolean isIpv4(String s) {
    String[] octets = s.split("\\.", -1);
    if (octets.length != 4) {
      return false;
    }
    for (String octet : octets) {
      if (octet.isEmpty() || octet.length() > 3 || (octet.length() > 1 && octet.charAt(0) == '0')) {
        return false;
      }
      for (int i = 0; i < octet.length(); i++) {
        if (!isDigit(octet.charAt(i))) {
          return false;
        }
      }
      if (Integer.parseInt(octet) > 255) {
        return false;
      }
    }
    return true;
  }

  private static boolean isUnreserved(char c) {
    return isAlpha(c) || isDigit(c) || c == '-' || c == '.' || c == '_' || c == '~';
  }

  private static boolean isAlpha(char c) {
    return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z');
  }

  private static boolean isDigit(char c) {
    return c >= '0' && c <= '9';
  }

  private static boolean isHex(char c) {
    return isDigit(c) || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F');
  }
}
