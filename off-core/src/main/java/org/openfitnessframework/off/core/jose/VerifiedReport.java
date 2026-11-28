package org.openfitnessframework.off.core.jose;

import java.util.Arrays;
import java.util.Objects;
import org.openfitnessframework.off.core.model.FitnessReportCredential;

/**
 * A report credential whose ES256 signature was verified (OFF 0.3 §8.1).
 *
 * <p>Holds the authenticated credential, exactly the decoded payload bytes of the JWS (for digests
 * and deduplication, PROJ-9), the key that verified the signature and the {@code kid} of the
 * protected header. Validity window, subject and freshness are not checked here; they are steps of
 * the evaluation. Instances are immutable and thread-safe.
 *
 * @see ReportVerifier
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §8.1</a>
 */
public final class VerifiedReport {

  private final FitnessReportCredential credential;
  private final byte[] payloadBytes;
  private final P256PublicKey key;
  private final String kid;

  VerifiedReport(
      FitnessReportCredential credential, byte[] payloadBytes, P256PublicKey key, String kid) {
    this.credential = Objects.requireNonNull(credential, "credential");
    this.payloadBytes = payloadBytes.clone();
    this.key = Objects.requireNonNull(key, "key");
    this.kid = Objects.requireNonNull(kid, "kid");
  }

  /**
   * Returns the credential read from the payload bytes.
   *
   * @return the credential
   */
  public FitnessReportCredential credential() {
    return credential;
  }

  /**
   * Returns the original payload bytes: exactly the decoded payload segment of the JWS, never
   * re-serialised.
   *
   * @return a fresh copy of the bytes
   */
  public byte[] payloadBytes() {
    return payloadBytes.clone();
  }

  /**
   * Returns the key that verified the signature.
   *
   * @return the key from the key lookup
   */
  public P256PublicKey key() {
    return key;
  }

  /**
   * Returns the {@code kid} of the protected header.
   *
   * @return the key ID
   */
  public String kid() {
    return kid;
  }

  @Override
  public boolean equals(Object other) {
    return other instanceof VerifiedReport r
        && credential.equals(r.credential)
        && Arrays.equals(payloadBytes, r.payloadBytes)
        && key.equals(r.key)
        && kid.equals(r.kid);
  }

  @Override
  public int hashCode() {
    return Objects.hash(credential, Arrays.hashCode(payloadBytes), key, kid);
  }

  @Override
  public String toString() {
    return "VerifiedReport[id="
        + credential.id()
        + ", issuer="
        + credential.issuer()
        + ", kid="
        + kid
        + "]";
  }
}
