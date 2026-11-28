package org.openfitnessframework.off.core.canon;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Objects;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.Violation;
import org.openfitnessframework.off.core.ViolationCode;
import org.openfitnessframework.off.core.model.ArtifactRef;
import org.openfitnessframework.off.core.model.Digest;

/**
 * SHA-256 byte digests and their verification against an {@code ArtifactRef} (OFF 0.3 §4.3).
 *
 * <p>A digest covers exactly the given bytes. It is a byte digest, not a digest of a canonical
 * form: a pretty-printed copy of a JSON document has another digest. To pin JSON, write it with
 * {@link Jcs#pin} first.
 *
 * <p>All methods are thread-safe and keep no state.
 *
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §4.3</a>
 */
public final class Digests {

  private static final char[] HEX = "0123456789abcdef".toCharArray();

  private Digests() {}

  /**
   * Computes the SHA-256 digest of exactly the given bytes.
   *
   * @param bytes the bytes
   * @return the digest object with algorithm {@code sha-256} and 64 lowercase hexadecimal
   *     characters; the empty sequence gives {@code e3b0c442…b855}
   * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §4.3</a>
   */
  public static Digest sha256(byte[] bytes) {
    Objects.requireNonNull(bytes, "bytes");
    MessageDigest md;
    try {
      md = MessageDigest.getInstance("SHA-256");
    } catch (NoSuchAlgorithmException e) {
      // every Java platform must provide SHA-256
      throw new IllegalStateException("SHA-256 is not available", e);
    }
    byte[] hash = md.digest(bytes);
    char[] hex = new char[hash.length * 2];
    for (int i = 0; i < hash.length; i++) {
      hex[2 * i] = HEX[(hash[i] >> 4) & 0xf];
      hex[2 * i + 1] = HEX[hash[i] & 0xf];
    }
    return new Digest(Digest.SHA_256, new String(hex));
  }

  /**
   * Verifies bytes against a reference: valid if the SHA-256 of the bytes equals {@code
   * digest.value}. The {@code id} is not checked.
   *
   * <p>Violation code: {@code DIGEST_MISMATCH} at pointer {@code ""}; the message names the
   * expected and the actual digest. It maps to the specification reason code {@code
   * DIGEST_MISMATCH}.
   *
   * @param ref the reference
   * @param bytes the bytes
   * @return the same bytes (not copied) if they match, otherwise the violation
   * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §4.3</a>
   */
  public static Validation<byte[]> verify(ArtifactRef ref, byte[] bytes) {
    Objects.requireNonNull(ref, "ref");
    Digest actual = sha256(bytes);
    if (actual.value().equals(ref.digest().value())) {
      return Validation.valid(bytes);
    }
    return Validation.invalid(
        new Violation(ViolationCode.DIGEST_MISMATCH, "", mismatchMessage(ref, actual)));
  }

  /** The message of a digest mismatch. */
  private static String mismatchMessage(ArtifactRef ref, Digest actual) {
    return "digest mismatch for "
        + ref.id()
        + ": expected sha-256 "
        + ref.digest().value()
        + ", actual sha-256 "
        + actual.value();
  }
}
