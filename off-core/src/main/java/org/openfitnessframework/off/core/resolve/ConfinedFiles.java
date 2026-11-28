package org.openfitnessframework.off.core.resolve;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import org.openfitnessframework.off.core.OffException;
import org.openfitnessframework.off.core.resolve.ArtifactResolver.Lookup;

/** Opens files only if their real path lies inside a root directory. */
final class ConfinedFiles {

  private ConfinedFiles() {}

  /**
   * Returns the real path of a directory.
   *
   * @throws OffException if it does not exist, is not a directory or cannot be read
   */
  static Path root(Path directory) {
    Path real;
    try {
      real = directory.toRealPath();
    } catch (IOException e) {
      throw new OffException("directory " + directory + " cannot be read", e);
    }
    if (!Files.isDirectory(real)) {
      String message = "not a directory: " + directory;
      throw new OffException(message, new IOException(message));
    }
    return real;
  }

  /**
   * Opens a file below the root, after resolving symbolic links.
   *
   * @param root the real path of the root directory
   * @param relative the relative path with {@code /} separators
   * @return the stream, or missing if the file does not exist, is not a regular file or lies
   *     outside the root
   * @throws OffException if an I/O operation fails
   */
  static Lookup open(Path root, String relative) {
    Path real;
    try {
      real = root.resolve(relative).toRealPath();
    } catch (InvalidPathException e) {
      return Lookup.missing("path " + relative + " is not valid on this system");
    } catch (NoSuchFileException e) {
      return Lookup.missing("file " + relative + " does not exist in " + root);
    } catch (IOException e) {
      throw new OffException("file " + relative + " in " + root + " cannot be resolved", e);
    }
    if (!real.startsWith(root) || real.equals(root)) {
      return Lookup.missing(
          "file " + relative + " resolves to " + real + ", outside " + root + "; not read");
    }
    if (!Files.isRegularFile(real)) {
      return Lookup.missing("file " + relative + " in " + root + " is not a regular file");
    }
    try {
      return Lookup.found(Files.newInputStream(real));
    } catch (NoSuchFileException e) {
      return Lookup.missing("file " + relative + " does not exist in " + root);
    } catch (IOException e) {
      throw new OffException("file " + relative + " in " + root + " cannot be read", e);
    }
  }
}
