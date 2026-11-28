package org.openfitnessframework.off.core.canon;

import java.util.Arrays;
import java.util.Objects;
import org.openfitnessframework.off.core.model.ArtifactRef;

/**
 * JCS bytes together with the {@code ArtifactRef} whose digest verifies against exactly these
 * bytes, as created by {@link Jcs#pin}. Immutable: the bytes are copied in and out.
 *
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §4.3</a>
 */
public final class PinnedArtifact {

  private final byte[] bytes;
  private final ArtifactRef ref;

  PinnedArtifact(byte[] bytes, ArtifactRef ref) {
    this.bytes = bytes.clone();
    this.ref = Objects.requireNonNull(ref, "ref");
  }

  /**
   * Returns the JCS bytes.
   *
   * @return a copy of the bytes
   */
  public byte[] bytes() {
    return bytes.clone();
  }

  /**
   * Returns the reference that pins the bytes.
   *
   * @return the reference
   */
  public ArtifactRef ref() {
    return ref;
  }

  @Override
  public boolean equals(Object other) {
    return other instanceof PinnedArtifact p && ref.equals(p.ref) && Arrays.equals(bytes, p.bytes);
  }

  @Override
  public int hashCode() {
    return 31 * ref.hashCode() + Arrays.hashCode(bytes);
  }

  @Override
  public String toString() {
    return "PinnedArtifact[ref=" + ref + ", length=" + bytes.length + "]";
  }
}
