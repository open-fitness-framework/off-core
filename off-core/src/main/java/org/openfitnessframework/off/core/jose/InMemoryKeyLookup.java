package org.openfitnessframework.off.core.jose;

import java.security.interfaces.ECPublicKey;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.openfitnessframework.off.core.model.PublicKeyJwk;

/**
 * A {@link KeyLookup} over a fixed list of (issuer, kid, public key) entries (OFF 0.3 §8.1).
 *
 * <p>{@code issuer} and {@code kid} are matched as exact strings (no URI normalisation) and only
 * for {@code alg} {@code ES256}. Keys are validated when they are added ({@link
 * IllegalArgumentException} for a key that is not a valid P-256 point), never during verification.
 * Instances are immutable and thread-safe.
 *
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §8.1</a>
 */
public final class InMemoryKeyLookup implements KeyLookup {

  private final Map<Entry, P256PublicKey> keys;

  private InMemoryKeyLookup(Map<Entry, P256PublicKey> keys) {
    this.keys = Map.copyOf(keys);
  }

  /**
   * Starts a builder.
   *
   * @return an empty builder
   */
  public static Builder builder() {
    return new Builder();
  }

  /**
   * Creates a lookup with exactly one entry.
   *
   * @param issuer the issuer
   * @param kid the key ID
   * @param key the key
   * @return the lookup
   */
  public static InMemoryKeyLookup of(String issuer, String kid, P256PublicKey key) {
    return builder().add(issuer, kid, key).build();
  }

  @Override
  public Optional<P256PublicKey> find(String issuer, String kid, String alg) {
    Objects.requireNonNull(issuer, "issuer");
    Objects.requireNonNull(kid, "kid");
    Objects.requireNonNull(alg, "alg");
    if (!alg.equals("ES256")) {
      return Optional.empty();
    }
    return Optional.ofNullable(keys.get(new Entry(issuer, kid)));
  }

  /**
   * Returns the number of entries.
   *
   * @return the number of (issuer, kid) entries
   */
  public int size() {
    return keys.size();
  }

  @Override
  public String toString() {
    List<String> entries =
        keys.keySet().stream().map(e -> e.issuer() + " " + e.kid()).sorted().toList();
    return "InMemoryKeyLookup" + entries;
  }

  private record Entry(String issuer, String kid) {}

  /** Collects the entries of an {@link InMemoryKeyLookup}. Not thread-safe. */
  public static final class Builder {
    private final Map<Entry, P256PublicKey> keys = new LinkedHashMap<>();

    private Builder() {}

    /**
     * Adds an entry.
     *
     * @param issuer the issuer, matched exactly
     * @param kid the key ID, matched exactly
     * @param key the key
     * @return this builder
     * @throws IllegalArgumentException if the pair (issuer, kid) was already added
     */
    public Builder add(String issuer, String kid, P256PublicKey key) {
      Entry entry =
          new Entry(Objects.requireNonNull(issuer, "issuer"), Objects.requireNonNull(kid, "kid"));
      Objects.requireNonNull(key, "key");
      if (keys.containsKey(entry)) {
        throw new IllegalArgumentException(
            "the key " + kid + " of issuer " + issuer + " was already added");
      }
      keys.put(entry, key);
      return this;
    }

    /**
     * Adds an entry with a JDK public key.
     *
     * @param issuer the issuer, matched exactly
     * @param kid the key ID, matched exactly
     * @param key the key
     * @return this builder
     * @throws IllegalArgumentException if the key is not a valid P-256 key, or the pair was already
     *     added
     */
    public Builder add(String issuer, String kid, ECPublicKey key) {
      return add(issuer, kid, P256PublicKey.of(key));
    }

    /**
     * Adds an entry with a public JWK.
     *
     * @param issuer the issuer, matched exactly
     * @param kid the key ID, matched exactly
     * @param key the key
     * @return this builder
     * @throws IllegalArgumentException if the pair was already added
     */
    public Builder add(String issuer, String kid, PublicKeyJwk key) {
      return add(issuer, kid, P256PublicKey.of(key));
    }

    /**
     * Builds the immutable lookup.
     *
     * @return the lookup
     */
    public InMemoryKeyLookup build() {
      return new InMemoryKeyLookup(keys);
    }
  }
}
