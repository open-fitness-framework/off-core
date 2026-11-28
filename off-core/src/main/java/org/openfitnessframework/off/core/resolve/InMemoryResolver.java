package org.openfitnessframework.off.core.resolve;

import java.io.ByteArrayInputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import org.openfitnessframework.off.core.canon.Digests;
import org.openfitnessframework.off.core.model.ArtifactRef;
import org.openfitnessframework.off.core.model.Digest;
import org.openfitnessframework.off.core.value.Uris;

/**
 * Resolves artifacts from bytes held in memory, by {@code id} and digest.
 *
 * <p>The digest is computed when bytes are added. A lookup finds the bytes only for exactly the
 * {@code id} and digest they were added with. Immutable after {@link Builder#build()} and
 * thread-safe.
 *
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §4.3</a>
 */
public final class InMemoryResolver implements ArtifactResolver {

  private record Key(String id, String digest) {}

  private final Map<Key, byte[]> artifacts;

  private InMemoryResolver(Map<Key, byte[]> artifacts) {
    this.artifacts = Map.copyOf(artifacts);
  }

  /**
   * Starts a new resolver.
   *
   * @return an empty builder
   */
  public static Builder builder() {
    return new Builder();
  }

  @Override
  public Lookup lookup(ArtifactRef ref) {
    byte[] bytes = artifacts.get(new Key(ref.id(), ref.digest().value()));
    return bytes == null
        ? Lookup.missing("in memory: no artifact with id " + ref.id() + " and this digest")
        : Lookup.found(new ByteArrayInputStream(bytes));
  }

  /** Collects the artifacts of an {@link InMemoryResolver}. Not thread-safe. */
  public static final class Builder {

    private final Map<Key, byte[]> artifacts = new HashMap<>();

    private Builder() {}

    /**
     * Adds bytes under an {@code id}; their SHA-256 is computed now and the bytes are copied.
     * Adding the same {@code id} with other bytes keeps both.
     *
     * @param id the identifier, an absolute URI
     * @param bytes the bytes
     * @return this builder
     * @throws IllegalArgumentException if the id is not an absolute URI
     */
    public Builder add(String id, byte[] bytes) {
      Objects.requireNonNull(id, "id");
      Objects.requireNonNull(bytes, "bytes");
      if (!Uris.isAbsolute(id)) {
        throw new IllegalArgumentException("id is not an absolute URI: " + id);
      }
      Digest digest = Digests.sha256(bytes);
      artifacts.put(new Key(id, digest.value()), bytes.clone());
      return this;
    }

    /**
     * Creates the immutable resolver; later additions to this builder do not change it.
     *
     * @return the resolver
     */
    public InMemoryResolver build() {
      return new InMemoryResolver(artifacts);
    }
  }
}
