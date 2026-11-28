package org.openfitnessframework.off.core.resolve;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.Arrays;
import java.util.Objects;
import org.openfitnessframework.off.core.ViolationCode;
import org.openfitnessframework.off.core.model.ArtifactRef;
import org.openfitnessframework.off.core.model.Digest;

/**
 * The result of a {@link VerifiedResolution}: exactly one of {@link Verified}, {@link NotFound},
 * {@link DigestMismatch} or {@link ResourceLimit}.
 *
 * <p>What a missing or mismatching artifact means for an evaluation (for example {@code
 * INVALID_PROFILE} or {@code POLICY_UNAVAILABLE}) is decided by the caller.
 *
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §4.3</a>
 */
public sealed interface Resolution {

  /**
   * Returns the reference that was resolved.
   *
   * @return the reference
   */
  ArtifactRef ref();

  /**
   * Tells whether the bytes were found and verified.
   *
   * @return {@code true} only for {@link Verified}
   */
  default boolean isVerified() {
    return this instanceof Verified;
  }

  /** Bytes whose SHA-256 equals the reference's digest. Immutable. */
  final class Verified implements Resolution {
    private final ArtifactRef ref;
    private final byte[] bytes;

    Verified(ArtifactRef ref, byte[] bytes) {
      this.ref = Objects.requireNonNull(ref, "ref");
      this.bytes = bytes.clone();
    }

    @Override
    public ArtifactRef ref() {
      return ref;
    }

    /**
     * Returns the verified bytes.
     *
     * @return a copy of the bytes
     */
    public byte[] bytes() {
      return bytes.clone();
    }

    /**
     * Returns the number of bytes.
     *
     * @return the length
     */
    public int length() {
      return bytes.length;
    }

    /**
     * Returns a stream over the verified bytes.
     *
     * @return a new stream
     */
    public InputStream inputStream() {
      return new ByteArrayInputStream(bytes);
    }

    @Override
    public boolean equals(Object other) {
      return other instanceof Verified v && ref.equals(v.ref) && Arrays.equals(bytes, v.bytes);
    }

    @Override
    public int hashCode() {
      return 31 * ref.hashCode() + Arrays.hashCode(bytes);
    }

    @Override
    public String toString() {
      return "Verified[ref=" + ref + ", length=" + bytes.length + "]";
    }
  }

  /**
   * No resolver has the artifact.
   *
   * @param ref the reference
   * @param message the reasons of the resolvers, in English
   */
  record NotFound(ArtifactRef ref, String message) implements Resolution {
    /** Creates the result. */
    public NotFound {
      Objects.requireNonNull(ref, "ref");
      Objects.requireNonNull(message, "message");
    }
  }

  /**
   * The first resolver that had the artifact delivered bytes with another SHA-256. Maps to the
   * specification reason code {@code DIGEST_MISMATCH}.
   *
   * @param ref the reference
   * @param actual the digest of the delivered bytes
   * @param message the expected and the actual digest, in English
   */
  record DigestMismatch(ArtifactRef ref, Digest actual, String message) implements Resolution {
    /** Creates the result. */
    public DigestMismatch {
      Objects.requireNonNull(ref, "ref");
      Objects.requireNonNull(actual, "actual");
      Objects.requireNonNull(message, "message");
    }

    /**
     * Returns the violation code of this result.
     *
     * @return {@link ViolationCode#DIGEST_MISMATCH}
     */
    public ViolationCode code() {
      return ViolationCode.DIGEST_MISMATCH;
    }
  }

  /**
   * The first resolver that had the artifact delivered more bytes than the limit; reading stopped
   * at the limit. Maps to the specification reason code {@code RESOURCE_LIMIT}.
   *
   * @param ref the reference
   * @param maxBytes the limit that was exceeded
   * @param message the limit, in English
   */
  record ResourceLimit(ArtifactRef ref, int maxBytes, String message) implements Resolution {
    /** Creates the result. */
    public ResourceLimit {
      Objects.requireNonNull(ref, "ref");
      Objects.requireNonNull(message, "message");
    }

    /**
     * Returns the violation code of this result.
     *
     * @return {@link ViolationCode#RESOURCE_LIMIT}
     */
    public ViolationCode code() {
      return ViolationCode.RESOURCE_LIMIT;
    }
  }
}
