package org.openfitnessframework.off.core.model.internal;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.ViolationCode;
import org.openfitnessframework.off.core.json.JsonArray;
import org.openfitnessframework.off.core.json.JsonObject;
import org.openfitnessframework.off.core.json.JsonPointer;
import org.openfitnessframework.off.core.json.JsonValue;
import org.openfitnessframework.off.core.model.Digest;

/**
 * Checks an {@code artifacts.json} index (off-core format, proposed to off-conformance in <a
 * href="https://github.com/open-fitness-framework/off-conformance/issues/2">off-conformance#2</a>):
 * an object with exactly {@code artifacts}, an array of entries with exactly {@code id} (absolute
 * URI), {@code digest} (§4.3 digest object) and {@code path} (confined relative path).
 *
 * <p>Codes: {@code WRONG_JSON_TYPE}, {@code MISSING_MEMBER}, {@code UNKNOWN_MEMBER}, {@code
 * INVALID_URI}, {@code INVALID_DIGEST}, {@code INVALID_PATH}, {@code DUPLICATE_ENTRY} (same {@code
 * id} and digest again, at the second entry).
 */
public final class ArtifactIndexReader {

  /**
   * One checked index entry.
   *
   * @param id the identifier
   * @param digest the digest
   * @param path the confined relative path with {@code /} separators
   */
  public record Entry(String id, Digest digest, String path) {}

  private record Key(String id, String digest) {}

  private ArtifactIndexReader() {}

  /**
   * Checks an index tree.
   *
   * @param root the parsed {@code artifacts.json}
   * @return the entries in document order, or all violations in document order
   */
  public static Validation<List<Entry>> read(JsonValue root) {
    return ReportReader.read(root, ArtifactIndexReader::readIndex);
  }

  private static @Nullable List<Entry> readIndex(ReportReader r, JsonValue node, String pointer) {
    int start = r.out.size();
    JsonObject o = r.object(node, pointer);
    if (o == null) {
      return null;
    }
    r.members(o, pointer, List.of("artifacts"), ReportReader.NONE);
    JsonArray array = r.array(o, pointer, "artifacts");
    List<Entry> entries = new ArrayList<>();
    if (array != null) {
      Set<Key> seen = new HashSet<>();
      String at = JsonPointer.append(pointer, "artifacts");
      for (int i = 0; i < array.elements().size(); i++) {
        String entryPointer = JsonPointer.append(at, i);
        Entry entry = readEntry(r, array.elements().get(i), entryPointer, seen);
        if (entry != null) {
          entries.add(entry);
        }
      }
    }
    return r.ok(start) ? entries : null;
  }

  private static @Nullable Entry readEntry(
      ReportReader r, JsonValue node, String pointer, Set<Key> seen) {
    int start = r.out.size();
    JsonObject o = r.object(node, pointer);
    if (o == null) {
      return null;
    }
    r.members(o, pointer, List.of("id", "digest", "path"), ReportReader.NONE);
    String id = r.absoluteUri(o, pointer, "id");
    Digest digest = r.child(o, pointer, "digest", ReportReader::readDigest);
    String path = r.string(o, pointer, "path");
    if (path != null) {
      String problem = pathProblem(path);
      if (problem != null) {
        r.add(
            ViolationCode.INVALID_PATH,
            JsonPointer.append(pointer, "path"),
            "path \"" + path + "\" " + problem);
      }
    }
    if (id != null && digest != null && !seen.add(new Key(id, digest.value()))) {
      r.add(
          ViolationCode.DUPLICATE_ENTRY,
          pointer,
          "an entry with id " + id + " and this digest is already in the index");
    }
    return r.ok(start)
        ? new Entry(
            Objects.requireNonNull(id),
            Objects.requireNonNull(digest),
            Objects.requireNonNull(path))
        : null;
  }

  /** Returns why a path is not a confined relative path, or {@code null} if it is one. */
  static @Nullable String pathProblem(String path) {
    if (path.isEmpty()) {
      return "is empty";
    }
    if (path.charAt(0) == '/') {
      return "must be relative (no leading /)";
    }
    if (path.indexOf('\\') >= 0) {
      return "must use / as separator, not \\";
    }
    if (path.indexOf(':') >= 0) {
      return "must not contain a colon or drive letter";
    }
    if (path.indexOf('\0') >= 0) {
      return "must not contain NUL";
    }
    for (String segment : path.split("/", -1)) {
      if (segment.isEmpty()) {
        return "must not contain an empty segment";
      }
      if (segment.equals(".") || segment.equals("..")) {
        return "must not contain a \"" + segment + "\" segment";
      }
    }
    return null;
  }
}
