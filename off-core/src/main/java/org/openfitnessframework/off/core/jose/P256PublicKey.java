package org.openfitnessframework.off.core.jose;

import java.math.BigInteger;
import java.security.interfaces.ECPublicKey;
import java.util.Arrays;
import java.util.Objects;
import org.openfitnessframework.off.core.jose.internal.Base64Url;
import org.openfitnessframework.off.core.jose.internal.P256;
import org.openfitnessframework.off.core.model.PublicKeyJwk;

/**
 * A validated P-256 public key for ES256 verification (OFF 0.3 §8.1, §8.2).
 *
 * <p>An instance exists only for a point on P-256 with the P-256 domain parameters; every factory
 * method throws {@link IllegalArgumentException} otherwise. Because {@link KeyLookup} returns this
 * type, an invalid key is rejected when a lookup is built, never during verification. Two keys are
 * equal when their coordinates are equal. Instances are immutable and thread-safe.
 *
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §8.2</a>
 */
public final class P256PublicKey {

  private final byte[] x;
  private final byte[] y;
  private final ECPublicKey key;

  private P256PublicKey(BigInteger x, BigInteger y) {
    if (!P256.onCurve(x, y)) {
      throw new IllegalArgumentException("the point (x, y) is not on the P-256 curve");
    }
    this.x = P256.fixed(x);
    this.y = P256.fixed(y);
    this.key = P256.publicKey(x, y);
  }

  /**
   * Creates the key from a JDK public key.
   *
   * @param key an EC public key with the P-256 parameters
   * @return the validated key
   * @throws IllegalArgumentException if the key does not use P-256 or its point is not on the curve
   */
  public static P256PublicKey of(ECPublicKey key) {
    Objects.requireNonNull(key, "key");
    if (!P256.isP256(key.getParams())) {
      throw new IllegalArgumentException("the key does not use the curve P-256");
    }
    return new P256PublicKey(key.getW().getAffineX(), key.getW().getAffineY());
  }

  /**
   * Creates the key from a public JWK as used in trust policies.
   *
   * @param jwk the JWK; already validated as a point on P-256 by the model
   * @return the key
   */
  public static P256PublicKey of(PublicKeyJwk jwk) {
    Objects.requireNonNull(jwk, "jwk");
    return fromCoordinates(jwk.x(), jwk.y());
  }

  /**
   * Creates the key from its JWK coordinates.
   *
   * @param x the x coordinate, base64url without padding, 32 bytes
   * @param y the y coordinate, base64url without padding, 32 bytes
   * @return the validated key
   * @throws IllegalArgumentException if a coordinate is not canonical base64url of 32 bytes or the
   *     point is not on the curve
   */
  public static P256PublicKey fromCoordinates(String x, String y) {
    return new P256PublicKey(coordinate(x, "x"), coordinate(y, "y"));
  }

  static BigInteger coordinate(String text, String name) {
    Objects.requireNonNull(text, name);
    byte[] bytes = Base64Url.decode(text);
    if (bytes == null || bytes.length != P256.FIELD_BYTES) {
      throw new IllegalArgumentException(
          name + " must be base64url without padding encoding exactly 32 bytes");
    }
    return new BigInteger(1, bytes);
  }

  /**
   * Returns the x coordinate as used in a JWK.
   *
   * @return base64url without padding of the 32 bytes
   */
  public String x() {
    return Base64Url.encode(x);
  }

  /**
   * Returns the y coordinate as used in a JWK.
   *
   * @return base64url without padding of the 32 bytes
   */
  public String y() {
    return Base64Url.encode(y);
  }

  /**
   * Returns the key as JDK public key.
   *
   * @return the JDK key
   */
  public ECPublicKey toEcPublicKey() {
    return key;
  }

  /**
   * Returns the key as public JWK.
   *
   * @return the JWK
   */
  public PublicKeyJwk toJwk() {
    return new PublicKeyJwk(x(), y());
  }

  @Override
  public boolean equals(Object other) {
    return other instanceof P256PublicKey k && Arrays.equals(x, k.x) && Arrays.equals(y, k.y);
  }

  @Override
  public int hashCode() {
    return 31 * Arrays.hashCode(x) + Arrays.hashCode(y);
  }

  @Override
  public String toString() {
    return "P256PublicKey[x=" + x() + ", y=" + y() + "]";
  }
}
