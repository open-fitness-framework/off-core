package org.openfitnessframework.off.core.json;

/**
 * Builds JSON Pointers (RFC 6901) as used in {@link org.openfitnessframework.off.core.Violation}.
 *
 * <p>{@code ""} is the whole document; every reference token is escaped ({@code ~} → {@code ~0},
 * {@code /} → {@code ~1}).
 *
 * @see <a href="https://www.rfc-editor.org/rfc/rfc6901">RFC 6901</a>
 */
public final class JsonPointer {

  private JsonPointer() {}

  /**
   * Appends an object member name to a pointer.
   *
   * @param pointer the pointer of the object
   * @param name the member name (unescaped)
   * @return the pointer of the member
   */
  public static String append(String pointer, String name) {
    return pointer + "/" + escape(name);
  }

  /**
   * Appends an array index to a pointer.
   *
   * @param pointer the pointer of the array
   * @param index the element index, from 0
   * @return the pointer of the element
   */
  public static String append(String pointer, int index) {
    return pointer + "/" + index;
  }

  /**
   * Escapes one reference token.
   *
   * @param token the unescaped token
   * @return the token with {@code ~} as {@code ~0} and {@code /} as {@code ~1}
   */
  public static String escape(String token) {
    if (token.indexOf('~') < 0 && token.indexOf('/') < 0) {
      return token;
    }
    return token.replace("~", "~0").replace("/", "~1");
  }
}
