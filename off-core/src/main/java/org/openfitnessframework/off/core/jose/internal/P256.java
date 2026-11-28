package org.openfitnessframework.off.core.jose.internal;

import java.math.BigInteger;
import java.security.AlgorithmParameters;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.Signature;
import java.security.interfaces.ECPrivateKey;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECFieldFp;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.ECParameterSpec;
import java.security.spec.ECPoint;
import java.security.spec.ECPrivateKeySpec;
import java.security.spec.ECPublicKeySpec;
import java.util.Arrays;
import org.jspecify.annotations.Nullable;

/**
 * The curve P-256 (secp256r1, FIPS 186-4 D.1.2.3) and ES256 (RFC 7518 §3.4) with the JDK's
 * providers.
 *
 * <p>All methods are thread-safe; every signature operation uses a new {@link Signature} instance.
 */
public final class P256 {

  /** The field prime p. */
  public static final BigInteger P =
      new BigInteger("ffffffff00000001000000000000000000000000ffffffffffffffffffffffff", 16);

  /** The group order n. */
  public static final BigInteger N =
      new BigInteger("ffffffff00000000ffffffffffffffffbce6faada7179e84f3b9cac2fc632551", 16);

  private static final BigInteger A = P.subtract(BigInteger.valueOf(3));
  private static final BigInteger B =
      new BigInteger("5ac635d8aa3a93e7b3ebbd55769886bc651d06b0cc53b0f63bce3c3e27d2604b", 16);
  private static final BigInteger GX =
      new BigInteger("6b17d1f2e12c4247f8bce6e563a440f277037d812deb33a0f4a13945d898c296", 16);
  private static final BigInteger GY =
      new BigInteger("4fe342e2fe1a7f9b8ee7eb4a7c0f9e162bce33576b315ececbb6406837bf51f5", 16);

  /** Length of a coordinate, a scalar, and of R and S in bytes. */
  public static final int FIELD_BYTES = 32;

  /** Length of an ES256 signature R‖S in bytes. */
  public static final int SIGNATURE_BYTES = 64;

  private static final String ALGORITHM = "SHA256withECDSAinP1363Format";

  /** The JDK's parameter object for P-256. */
  public static final ECParameterSpec PARAMETERS = parameters();

  private P256() {}

  private static ECParameterSpec parameters() {
    try {
      AlgorithmParameters parameters = AlgorithmParameters.getInstance("EC");
      parameters.init(new ECGenParameterSpec("secp256r1"));
      return parameters.getParameterSpec(ECParameterSpec.class);
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException("the JDK does not support the curve P-256", e);
    }
  }

  /**
   * Tells whether parameters describe exactly P-256.
   *
   * @param spec the parameters
   * @return {@code true} for P-256
   */
  public static boolean isP256(ECParameterSpec spec) {
    return spec.getCurve().getField() instanceof ECFieldFp field
        && field.getP().equals(P)
        && spec.getCurve().getA().equals(A)
        && spec.getCurve().getB().equals(B)
        && spec.getGenerator().getAffineX().equals(GX)
        && spec.getGenerator().getAffineY().equals(GY)
        && spec.getOrder().equals(N)
        && spec.getCofactor() == 1;
  }

  /**
   * Tells whether (x, y) is an affine point of P-256: 0 ≤ x, y &lt; p and y² = x³ − 3x + b (mod p).
   *
   * @param x the x coordinate
   * @param y the y coordinate
   * @return {@code true} if the point is on the curve
   */
  public static boolean onCurve(BigInteger x, BigInteger y) {
    if (x.signum() < 0 || y.signum() < 0 || x.compareTo(P) >= 0 || y.compareTo(P) >= 0) {
      return false;
    }
    BigInteger left = y.multiply(y).mod(P);
    BigInteger right = x.pow(3).add(A.multiply(x)).add(B).mod(P);
    return left.equals(right);
  }

  /**
   * Computes the public point d·G.
   *
   * @param d the private scalar, 1 ≤ d &lt; n
   * @return the affine coordinates {x, y}
   */
  public static BigInteger[] multiplyGenerator(BigInteger d) {
    if (d.signum() <= 0 || d.compareTo(N) >= 0) {
      throw new IllegalArgumentException("the private scalar is not in 1 … n−1");
    }
    // Montgomery ladder over affine points; null is the point at infinity. R1 − R0 = G always.
    BigInteger @Nullable [] r0 = null;
    BigInteger @Nullable [] r1 = {GX, GY};
    for (int i = d.bitLength() - 1; i >= 0; i--) {
      if (d.testBit(i)) {
        r0 = add(r0, r1);
        r1 = doubled(r1);
      } else {
        r1 = add(r0, r1);
        r0 = doubled(r0);
      }
    }
    if (r0 == null) {
      // cannot happen for 1 ≤ d < n: the group order is prime
      throw new IllegalStateException("point at infinity");
    }
    return r0;
  }

  private static BigInteger @Nullable [] add(BigInteger @Nullable [] p, BigInteger @Nullable [] q) {
    if (p == null) {
      return q;
    }
    if (q == null) {
      return p;
    }
    if (p[0].equals(q[0])) {
      return p[1].equals(q[1]) ? doubled(p) : null;
    }
    BigInteger lambda = q[1].subtract(p[1]).multiply(q[0].subtract(p[0]).modInverse(P)).mod(P);
    BigInteger x = lambda.multiply(lambda).subtract(p[0]).subtract(q[0]).mod(P);
    BigInteger y = lambda.multiply(p[0].subtract(x)).subtract(p[1]).mod(P);
    return new BigInteger[] {x, y};
  }

  private static BigInteger @Nullable [] doubled(BigInteger @Nullable [] p) {
    // y = 0 does not occur on P-256 (the group order is odd)
    if (p == null) {
      return null;
    }
    BigInteger three = BigInteger.valueOf(3);
    BigInteger lambda =
        three.multiply(p[0].multiply(p[0])).add(A).multiply(p[1].shiftLeft(1).modInverse(P)).mod(P);
    BigInteger x = lambda.multiply(lambda).subtract(p[0].shiftLeft(1)).mod(P);
    BigInteger y = lambda.multiply(p[0].subtract(x)).subtract(p[1]).mod(P);
    return new BigInteger[] {x, y};
  }

  /**
   * Creates a JDK public key for a point on P-256.
   *
   * @param x the x coordinate
   * @param y the y coordinate
   * @return the key
   */
  public static ECPublicKey publicKey(BigInteger x, BigInteger y) {
    try {
      return (ECPublicKey)
          KeyFactory.getInstance("EC")
              .generatePublic(new ECPublicKeySpec(new ECPoint(x, y), PARAMETERS));
    } catch (GeneralSecurityException e) {
      throw new IllegalArgumentException("not a P-256 public key", e);
    }
  }

  /**
   * Creates a JDK private key for a scalar of P-256.
   *
   * @param d the scalar
   * @return the key
   */
  public static ECPrivateKey privateKey(BigInteger d) {
    try {
      return (ECPrivateKey)
          KeyFactory.getInstance("EC").generatePrivate(new ECPrivateKeySpec(d, PARAMETERS));
    } catch (GeneralSecurityException e) {
      // never contains the key: the message is fixed
      throw new IllegalArgumentException("not a P-256 private key");
    }
  }

  /**
   * Signs bytes with ES256.
   *
   * @param key the private key
   * @param data the bytes to sign
   * @return the signature R‖S, 64 bytes
   */
  public static byte[] sign(ECPrivateKey key, byte[] data) {
    try {
      Signature signature = Signature.getInstance(ALGORITHM);
      signature.initSign(key);
      signature.update(data);
      return signature.sign();
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException("ES256 signing failed", e);
    }
  }

  /**
   * Verifies an ES256 signature R‖S. R and S must be in 1 … n−1.
   *
   * @param key the public key
   * @param data the signed bytes
   * @param signature the signature
   * @return {@code true} if the signature is exactly 64 bytes, in range and valid
   */
  public static boolean verify(ECPublicKey key, byte[] data, byte[] signature) {
    if (!inRange(signature)) {
      return false;
    }
    try {
      Signature verifier = Signature.getInstance(ALGORITHM);
      verifier.initVerify(key);
      verifier.update(data);
      return verifier.verify(signature);
    } catch (GeneralSecurityException e) {
      return false;
    }
  }

  /**
   * Tells whether a signature is 64 bytes with R and S in 1 … n−1.
   *
   * @param signature the signature
   * @return {@code true} if the form is right
   */
  public static boolean inRange(byte[] signature) {
    if (signature.length != SIGNATURE_BYTES) {
      return false;
    }
    BigInteger r = new BigInteger(1, Arrays.copyOfRange(signature, 0, FIELD_BYTES));
    BigInteger s = new BigInteger(1, Arrays.copyOfRange(signature, FIELD_BYTES, SIGNATURE_BYTES));
    return r.signum() > 0 && r.compareTo(N) < 0 && s.signum() > 0 && s.compareTo(N) < 0;
  }

  /**
   * Writes a non-negative number below 2^256 as 32 big-endian bytes.
   *
   * @param value the number
   * @return the 32 bytes
   */
  public static byte[] fixed(BigInteger value) {
    byte[] raw = value.toByteArray();
    byte[] out = new byte[FIELD_BYTES];
    int copy = Math.min(raw.length, FIELD_BYTES);
    System.arraycopy(raw, raw.length - copy, out, FIELD_BYTES - copy, copy);
    return out;
  }
}
