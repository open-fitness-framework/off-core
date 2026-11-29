package org.openfitnessframework.off.core.produce;

import java.util.Arrays;
import java.util.Objects;
import org.openfitnessframework.off.core.canon.Digests;
import org.openfitnessframework.off.core.model.Digest;

/**
 * The retrieval {@code id} and the exact bytes of one artifact (OFF 0.3 §4.3), as input of {@link
 * RequestAssembler} and {@link Preflight}.
 *
 * <p>The bytes are copied in and out; the value is immutable. The {@code id} is checked where it is
 * used (as an {@code ArtifactRef} {@code id}).
 *
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §4.3</a>
 */
public final class ArtifactBytes {

  private final String id;
  private final byte[] bytes;

  private ArtifactBytes(String id, byte[] bytes) {
    this.id = id;
    this.bytes = bytes;
  }

  /**
   * Creates the value.
   *
   * @param id the retrieval identifier
   * @param bytes the exact bytes, copied
   * @return the value
   */
  public static ArtifactBytes of(String id, byte[] bytes) {
    return new ArtifactBytes(
        Objects.requireNonNull(id, "id"), Objects.requireNonNull(bytes, "bytes").clone());
  }

  /**
   * Returns the retrieval identifier.
   *
   * @return the id
   */
  public String id() {
    return id;
  }

  /**
   * Returns a copy of the bytes.
   *
   * @return the bytes
   */
  public byte[] bytes() {
    return bytes.clone();
  }

  /**
   * Returns the SHA-256 digest of the bytes (PROJ-5).
   *
   * @return the digest
   */
  public Digest digest() {
    return Digests.sha256(bytes);
  }

  @Override
  public boolean equals(Object other) {
    return other instanceof ArtifactBytes a && id.equals(a.id) && Arrays.equals(bytes, a.bytes);
  }

  @Override
  public int hashCode() {
    return 31 * id.hashCode() + Arrays.hashCode(bytes);
  }

  @Override
  public String toString() {
    return "ArtifactBytes[id=" + id + ", length=" + bytes.length + "]";
  }
}
