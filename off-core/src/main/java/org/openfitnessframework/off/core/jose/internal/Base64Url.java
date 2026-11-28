package org.openfitnessframework.off.core.jose.internal;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import org.jspecify.annotations.Nullable;

/**
 * Strict base64url (RFC 4648 §5) without padding, as JWS Compact Serialization requires (RFC 7515
 * §2).
 *
 * <p>The decoder accepts only the alphabet {@code A–Z a–z 0–9 - _}: no padding, no whitespace, no
 * line breaks, and the unused bits of the last character must be zero, so every byte sequence has
 * exactly one accepted encoding.
 */
public final class Base64Url {

  private static final Base64.Encoder ENCODER = Base64.getUrlEncoder().withoutPadding();

  private Base64Url() {}

  /**
   * Encodes bytes as base64url without padding.
   *
   * @param bytes the bytes
   * @return the ASCII text
   */
  public static String encode(byte[] bytes) {
    return ENCODER.encodeToString(bytes);
  }

  /**
   * Decodes a canonical base64url text.
   *
   * @param text the text
   * @return the bytes, or {@code null} if the text is not canonical base64url without padding
   */
  public static byte @Nullable [] decode(String text) {
    byte[] ascii = new byte[text.length()];
    for (int i = 0; i < text.length(); i++) {
      char c = text.charAt(i);
      if (c > 0x7f) {
        return null;
      }
      ascii[i] = (byte) c;
    }
    return decode(ascii, 0, ascii.length);
  }

  /**
   * Decodes a canonical base64url range of ASCII bytes.
   *
   * @param src the bytes
   * @param from first index, inclusive
   * @param to last index, exclusive
   * @return the decoded bytes, or {@code null} if the range is not canonical base64url without
   *     padding
   */
  public static byte @Nullable [] decode(byte[] src, int from, int to) {
    int length = to - from;
    if (length % 4 == 1) {
      return null;
    }
    byte[] out = new byte[length * 3 / 4];
    int buffer = 0;
    int bits = 0;
    int o = 0;
    for (int i = from; i < to; i++) {
      int v = value(src[i]);
      if (v < 0) {
        return null;
      }
      buffer = (buffer << 6) | v;
      bits += 6;
      if (bits >= 8) {
        bits -= 8;
        out[o++] = (byte) (buffer >> bits);
        buffer &= (1 << bits) - 1;
      }
    }
    // the remaining 2 or 4 bits are not part of any byte and must be zero
    return buffer == 0 ? out : null;
  }

  /**
   * Encodes bytes as base64url without padding into ASCII bytes.
   *
   * @param bytes the bytes
   * @return the ASCII bytes
   */
  public static byte[] encodeToAscii(byte[] bytes) {
    return encode(bytes).getBytes(StandardCharsets.US_ASCII);
  }

  private static int value(byte b) {
    if (b >= 'A' && b <= 'Z') {
      return b - 'A';
    }
    if (b >= 'a' && b <= 'z') {
      return b - 'a' + 26;
    }
    if (b >= '0' && b <= '9') {
      return b - '0' + 52;
    }
    if (b == '-') {
      return 62;
    }
    if (b == '_') {
      return 63;
    }
    return -1;
  }
}
