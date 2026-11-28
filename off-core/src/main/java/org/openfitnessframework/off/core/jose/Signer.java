package org.openfitnessframework.off.core.jose;

import java.security.interfaces.ECPublicKey;

/**
 * Signs JWS signing input with ES256 (OFF 0.3 §8.1, RFC 7518 §3.4).
 *
 * <p>The SPI between off-core and a producer's key infrastructure (KMS, HSM, software key).
 * Implementations convert DER signatures of their backend to the raw form themselves. {@link
 * ReportSigner} verifies every signature with {@link #publicKey()} before it returns a JWS, so a
 * misconfigured signer fails immediately.
 *
 * @see SoftwareSigner
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §8.1</a>
 */
public interface Signer {

  /**
   * Returns the public key that belongs to the signing key.
   *
   * @return the P-256 public key
   */
  ECPublicKey publicKey();

  /**
   * Signs bytes with ECDSA on P-256 and SHA-256.
   *
   * @param signingInput the bytes to sign, {@code header-b64 "." payload-b64}
   * @return exactly 64 bytes: R‖S, 32 bytes each, big-endian (IEEE P1363), not DER
   */
  byte[] sign(byte[] signingInput);
}
