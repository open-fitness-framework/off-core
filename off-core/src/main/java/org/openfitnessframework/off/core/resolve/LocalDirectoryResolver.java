package org.openfitnessframework.off.core.resolve;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.openfitnessframework.off.core.OffException;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.json.JsonLimits;
import org.openfitnessframework.off.core.json.JsonValue;
import org.openfitnessframework.off.core.json.OffJson;
import org.openfitnessframework.off.core.model.ArtifactRef;
import org.openfitnessframework.off.core.model.internal.ArtifactIndexReader;

/**
 * Resolves artifacts from a local directory described by an index file {@value #INDEX_FILE}.
 *
 * <p>The index is an object with exactly {@code artifacts}, an array (may be empty) of entries with
 * exactly {@code id} (absolute URI), {@code digest} (digest object of §4.3) and {@code path}. A
 * {@code path} is non-empty and relative, uses {@code /} as separator and has no {@code .}, {@code
 * ..} or empty segment, no backslash, no colon or drive letter and no leading {@code /}. The format
 * is proposed to off-conformance in <a
 * href="https://github.com/open-fitness-framework/off-conformance/issues/2">off-conformance#2</a>.
 *
 * <p>The index is read once in {@link #open}. A lookup uses the entry with exactly the reference's
 * {@code id} and digest (no fallback to other digests of the same {@code id}). A missing file, a
 * file that is not a regular file and a file whose real path (after symbolic links) lies outside
 * the directory are "missing" with the reason; such files are never read. Immutable and
 * thread-safe.
 *
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §4.3</a>
 */
public final class LocalDirectoryResolver implements ArtifactResolver {

  /** The name of the index file in the directory. */
  public static final String INDEX_FILE = "artifacts.json";

  private record Key(String id, String digest) {}

  private final Path root;
  private final Map<Key, String> paths;

  private LocalDirectoryResolver(Path root, Map<Key, String> paths) {
    this.root = root;
    this.paths = Map.copyOf(paths);
  }

  /**
   * Reads and checks the index of a directory.
   *
   * <p>Violation codes (pointers into {@value #INDEX_FILE}): those of the strict JSON reader
   * ({@code JSON_SYNTAX}, {@code INVALID_ENCODING}, {@code DUPLICATE_MEMBER}, {@code
   * RESOURCE_LIMIT}), {@code WRONG_JSON_TYPE}, {@code MISSING_MEMBER}, {@code UNKNOWN_MEMBER},
   * {@code INVALID_URI}, {@code INVALID_DIGEST}, {@code INVALID_PATH} and {@code DUPLICATE_ENTRY}
   * (same {@code id} and same digest twice, at the second entry; the same {@code id} with different
   * digests is valid).
   *
   * @param directory the directory that contains {@value #INDEX_FILE}
   * @return the resolver, or all violations of the index
   * @throws OffException if the directory or the index file does not exist or cannot be read
   */
  public static Validation<LocalDirectoryResolver> open(Path directory) {
    Path root = ConfinedFiles.root(directory);
    byte[] bytes;
    // read one byte more than the reader accepts, so a huge index is RESOURCE_LIMIT, not memory
    try (InputStream in = Files.newInputStream(root.resolve(INDEX_FILE))) {
      bytes = in.readNBytes(JsonLimits.DEFAULTS.maxDocumentBytes() + 1);
    } catch (IOException e) {
      throw new OffException(INDEX_FILE + " in " + directory + " cannot be read", e);
    }
    Validation<JsonValue> json = OffJson.parse(bytes);
    if (!json.isValid()) {
      return Validation.invalid(json.violations());
    }
    Validation<List<ArtifactIndexReader.Entry>> entries = ArtifactIndexReader.read(json.value());
    return entries.map(list -> {
      Map<Key, String> paths = new HashMap<>();
      for (ArtifactIndexReader.Entry e : list) {
        paths.put(new Key(e.id(), e.digest().value()), e.path());
      }
      return new LocalDirectoryResolver(root, paths);
    });
  }

  @Override
  public Lookup lookup(ArtifactRef ref) {
    String path = paths.get(new Key(ref.id(), ref.digest().value()));
    if (path == null) {
      return Lookup.missing(
          INDEX_FILE + " in " + root + " has no entry with id " + ref.id() + " and this digest");
    }
    return ConfinedFiles.open(root, path);
  }
}
