package org.openfitnessframework.off.core.resolve;

import java.nio.file.Path;
import org.openfitnessframework.off.core.OffException;
import org.openfitnessframework.off.core.model.ArtifactRef;

/**
 * Resolves artifacts from a content-addressed directory: the bytes of digest {@code <hex>} are in
 * the file {@code sha-256/<hex>} (64 lowercase hexadecimal characters), independent of the {@code
 * id}.
 *
 * <p>A file whose real path (after symbolic links) lies outside the directory is never read; the
 * result is "missing". Immutable and thread-safe; files are read only on lookup.
 *
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §4.3</a>
 */
public final class ContentAddressedResolver implements ArtifactResolver {

  /** The subdirectory that holds the files, named after the digest algorithm. */
  public static final String SUBDIRECTORY = "sha-256";

  private final Path root;

  private ContentAddressedResolver(Path root) {
    this.root = root;
  }

  /**
   * Creates a resolver for a directory.
   *
   * @param directory the directory that contains {@code sha-256/}
   * @return the resolver
   * @throws OffException if the directory does not exist or cannot be read
   */
  public static ContentAddressedResolver open(Path directory) {
    return new ContentAddressedResolver(ConfinedFiles.root(directory));
  }

  @Override
  public Lookup lookup(ArtifactRef ref) {
    // the digest value is always 64 lowercase hex characters (checked by Digest)
    return ConfinedFiles.open(root, SUBDIRECTORY + "/" + ref.digest().value());
  }
}
