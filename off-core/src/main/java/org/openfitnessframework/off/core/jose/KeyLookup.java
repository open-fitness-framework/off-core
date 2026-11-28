package org.openfitnessframework.off.core.jose;

import java.util.Optional;

/**
 * Finds the public key that may verify a report credential (OFF 0.3 §8.1).
 *
 * <p>{@link ReportVerifier} calls the lookup with the {@code issuer} of the payload and the {@code
 * kid} and {@code alg} of the protected header, after the header, the algorithm and the payload
 * have been checked. A key carried in the report or the header is never used. Implementations must
 * be thread-safe if the verifier is used from several threads, and must not throw for unknown
 * issuers or keys. PROJ-8 adds a lookup from a trust policy.
 *
 * @see InMemoryKeyLookup
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §8.1, §8.2</a>
 */
@FunctionalInterface
public interface KeyLookup {

  /**
   * Finds the key for an issuer, key ID and algorithm.
   *
   * @param issuer the {@code issuer} of the payload, exactly as in the JSON
   * @param kid the {@code kid} of the protected header, exactly as in the JSON
   * @param alg the {@code alg} of the protected header; always {@code ES256}
   * @return the key, or empty if the issuer is not trusted with this key
   */
  Optional<P256PublicKey> find(String issuer, String kid, String alg);
}
