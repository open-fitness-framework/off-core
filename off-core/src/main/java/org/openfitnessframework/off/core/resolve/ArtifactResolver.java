package org.openfitnessframework.off.core.resolve;

import java.io.InputStream;
import java.util.Objects;
import org.openfitnessframework.off.core.OffException;
import org.openfitnessframework.off.core.model.ArtifactRef;

/**
 * Finds the bytes of an artifact (SPI).
 *
 * <p>A resolver does not verify anything; use it through {@link VerifiedResolution}, which checks
 * the digest and the size limit. Implementations must not use the network unless that is their
 * documented purpose, and must be safe to use from several threads.
 *
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §4.3</a>
 */
@FunctionalInterface
public interface ArtifactResolver {

  /**
   * Looks up an artifact.
   *
   * @param ref the reference to resolve
   * @return the bytes as a stream, or "missing" with a reason
   * @throws OffException if an I/O operation fails
   */
  Lookup lookup(ArtifactRef ref);

  /** The answer of a resolver: {@link Found} or {@link Missing}. */
  sealed interface Lookup permits Found, Missing {

    /**
     * Creates a "found" answer.
     *
     * @param stream the bytes; the caller reads and closes it
     * @return the answer
     */
    static Lookup found(InputStream stream) {
      return new Found(stream);
    }

    /**
     * Creates a "missing" answer.
     *
     * @param reason why the artifact was not found, in English
     * @return the answer
     */
    static Lookup missing(String reason) {
      return new Missing(reason);
    }
  }

  /**
   * The resolver has the artifact.
   *
   * @param stream the bytes; whoever receives it reads and closes it
   */
  record Found(InputStream stream) implements Lookup {
    /** Creates the answer. */
    public Found {
      Objects.requireNonNull(stream, "stream");
    }
  }

  /**
   * The resolver does not have the artifact.
   *
   * @param reason why, in English
   */
  record Missing(String reason) implements Lookup {
    /** Creates the answer. */
    public Missing {
      Objects.requireNonNull(reason, "reason");
    }
  }
}
