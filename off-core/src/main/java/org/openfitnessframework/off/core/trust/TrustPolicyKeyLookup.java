package org.openfitnessframework.off.core.trust;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.openfitnessframework.off.core.jose.KeyLookup;
import org.openfitnessframework.off.core.jose.P256PublicKey;
import org.openfitnessframework.off.core.model.KeyAlgorithm;
import org.openfitnessframework.off.core.model.TrustPolicy;
import org.openfitnessframework.off.core.model.TrustedIssuer;
import org.openfitnessframework.off.core.model.TrustedKey;

/**
 * The {@link KeyLookup} over the keys a trust policy pins (OFF 0.3 §8.1, §8.2).
 *
 * <p>Returns the key of the trusted-issuer entry whose {@code issuer} equals the payload's {@code
 * issuer} and whose key {@code id} equals the header's {@code kid}, both as exact strings, and only
 * for {@code alg} {@code ES256}. A {@code kid} of another issuer's entry never matches. A key
 * delivered by a report is never consulted. Instances are immutable and thread-safe.
 *
 * @see TrustPolicies#keyLookup(TrustPolicy)
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §8.1, §8.2</a>
 */
public final class TrustPolicyKeyLookup implements KeyLookup {

  private final Map<Entry, P256PublicKey> keys;

  private TrustPolicyKeyLookup(Map<Entry, P256PublicKey> keys) {
    this.keys = Map.copyOf(keys);
  }

  /**
   * Creates the lookup for a valid policy.
   *
   * @param policy the policy
   * @return the lookup
   */
  static TrustPolicyKeyLookup of(TrustPolicy policy) {
    Objects.requireNonNull(policy, "policy");
    Map<Entry, P256PublicKey> keys = new HashMap<>();
    for (TrustedIssuer trusted : policy.trustedIssuers()) {
      for (TrustedKey key : trusted.keys()) {
        // Every pinned key is ES256: KeyAlgorithm has no other constant (§8.2).
        keys.put(new Entry(trusted.issuer(), key.id()), P256PublicKey.of(key.key()));
      }
    }
    return new TrustPolicyKeyLookup(keys);
  }

  @Override
  public Optional<P256PublicKey> find(String issuer, String kid, String alg) {
    Objects.requireNonNull(issuer, "issuer");
    Objects.requireNonNull(kid, "kid");
    Objects.requireNonNull(alg, "alg");
    if (!alg.equals(KeyAlgorithm.ES256.specName())) {
      return Optional.empty();
    }
    return Optional.ofNullable(keys.get(new Entry(issuer, kid)));
  }

  /**
   * Returns the number of pinned keys.
   *
   * @return the number of (issuer, key id) entries
   */
  public int size() {
    return keys.size();
  }

  @Override
  public String toString() {
    return "TrustPolicyKeyLookup"
        + keys.keySet().stream().map(e -> e.issuer() + " " + e.kid()).sorted().toList();
  }

  private record Entry(String issuer, String kid) {}
}
