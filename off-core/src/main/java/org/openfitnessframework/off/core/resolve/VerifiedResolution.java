package org.openfitnessframework.off.core.resolve;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.openfitnessframework.off.core.OffException;
import org.openfitnessframework.off.core.canon.Digests;
import org.openfitnessframework.off.core.model.ArtifactRef;
import org.openfitnessframework.off.core.model.Digest;

/**
 * Resolves artifacts through a chain of {@link ArtifactResolver}s and returns only verified bytes
 * (OFF 0.3 §4.3).
 *
 * <p>The resolvers are asked in their configured order. The first one that finds the artifact
 * decides: its bytes are read up to the size limit and checked against the reference's digest, and
 * the result is {@link Resolution.Verified}, {@link Resolution.DigestMismatch} or {@link
 * Resolution.ResourceLimit}; the next resolver is never asked. If no resolver finds it, the result
 * is {@link Resolution.NotFound}. An {@link OffException} of a resolver propagates.
 *
 * <p>The size limit defaults to {@value #DEFAULT_MAX_BYTES} bytes (16 MiB); exactly the limit is
 * accepted. Immutable and thread-safe; keeps no cache.
 *
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §4.3</a>
 */
public final class VerifiedResolution {

  /** The default size limit: 16 MiB. */
  public static final int DEFAULT_MAX_BYTES = 16 * 1024 * 1024;

  /** The largest configurable limit (the largest array the JVM reliably allocates). */
  public static final int MAX_LIMIT = Integer.MAX_VALUE - 8;

  private final List<ArtifactResolver> resolvers;
  private final int maxBytes;

  private VerifiedResolution(List<ArtifactResolver> resolvers, int maxBytes) {
    this.resolvers = resolvers;
    this.maxBytes = maxBytes;
  }

  /**
   * Creates a verified resolution over resolvers in this order, with the default limit.
   *
   * @param resolvers the resolvers, at least one
   * @return the verified resolution
   * @throws IllegalArgumentException if no resolver is given
   */
  public static VerifiedResolution of(ArtifactResolver... resolvers) {
    return of(List.of(resolvers));
  }

  /**
   * Creates a verified resolution over resolvers in list order, with the default limit.
   *
   * @param resolvers the resolvers, at least one
   * @return the verified resolution
   * @throws IllegalArgumentException if the list is empty
   */
  public static VerifiedResolution of(List<ArtifactResolver> resolvers) {
    List<ArtifactResolver> copy = List.copyOf(resolvers);
    if (copy.isEmpty()) {
      throw new IllegalArgumentException("at least one resolver is required");
    }
    return new VerifiedResolution(copy, DEFAULT_MAX_BYTES);
  }

  /**
   * Returns a copy with another size limit.
   *
   * @param maxBytes the largest accepted number of bytes, 0 … {@value #MAX_LIMIT}
   * @return the new verified resolution
   * @throws IllegalArgumentException if the limit is out of range
   */
  public VerifiedResolution withMaxBytes(int maxBytes) {
    if (maxBytes < 0 || maxBytes > MAX_LIMIT) {
      throw new IllegalArgumentException("maxBytes must be 0 … " + MAX_LIMIT + ": " + maxBytes);
    }
    return new VerifiedResolution(resolvers, maxBytes);
  }

  /**
   * Returns the size limit.
   *
   * @return the largest accepted number of bytes
   */
  public int maxBytes() {
    return maxBytes;
  }

  /**
   * Resolves an artifact.
   *
   * @param ref the reference
   * @return exactly one of verified bytes, not found, digest mismatch ({@code DIGEST_MISMATCH}) or
   *     resource limit ({@code RESOURCE_LIMIT})
   * @throws OffException if a resolver fails with an I/O error
   */
  public Resolution resolve(ArtifactRef ref) {
    Objects.requireNonNull(ref, "ref");
    List<String> reasons = new ArrayList<>();
    for (ArtifactResolver resolver : resolvers) {
      ArtifactResolver.Lookup lookup =
          Objects.requireNonNull(resolver.lookup(ref), "resolver returned null");
      switch (lookup) {
        case ArtifactResolver.Found found -> {
          return verify(ref, found.stream());
        }
        case ArtifactResolver.Missing missing -> reasons.add(missing.reason());
      }
    }
    return new Resolution.NotFound(
        ref, "artifact " + ref.id() + " not found: " + String.join("; ", reasons));
  }

  private Resolution verify(ArtifactRef ref, InputStream stream) {
    byte[] bytes;
    try (InputStream in = stream) {
      // one byte more than allowed tells whether the limit is exceeded; reading stops there
      bytes = in.readNBytes(maxBytes + 1);
    } catch (IOException e) {
      throw new OffException("reading artifact " + ref.id() + " failed", e);
    }
    if (bytes.length > maxBytes) {
      return new Resolution.ResourceLimit(
          ref, maxBytes, "artifact " + ref.id() + " is larger than " + maxBytes + " bytes");
    }
    Digest actual = Digests.sha256(bytes);
    if (!actual.value().equals(ref.digest().value())) {
      return new Resolution.DigestMismatch(
          ref,
          actual,
          "digest mismatch for "
              + ref.id()
              + ": expected sha-256 "
              + ref.digest().value()
              + ", actual sha-256 "
              + actual.value());
    }
    return new Resolution.Verified(ref, bytes);
  }
}
