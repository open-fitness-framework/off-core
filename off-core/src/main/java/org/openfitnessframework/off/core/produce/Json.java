package org.openfitnessframework.off.core.produce;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.openfitnessframework.off.core.Violation;
import org.openfitnessframework.off.core.json.JsonObject;
import org.openfitnessframework.off.core.json.JsonString;
import org.openfitnessframework.off.core.json.JsonValue;
import org.openfitnessframework.off.core.model.Digest;

/** Small JSON helpers of the producer helpers. */
final class Json {

  private Json() {}

  /** An object from name/value pairs in this order; {@code null} values are left out. */
  static JsonObject object(@Nullable Object... namesAndValues) {
    Map<String, JsonValue> members = new LinkedHashMap<>();
    for (int i = 0; i < namesAndValues.length; i += 2) {
      Object value = namesAndValues[i + 1];
      if (value != null) {
        members.put(String.valueOf(namesAndValues[i]), (JsonValue) value);
      }
    }
    return new JsonObject(members);
  }

  /** A JSON string, {@code null} for {@code null}. */
  static @Nullable JsonString str(@Nullable String text) {
    return text == null ? null : new JsonString(text);
  }

  /** The JSON form of an {@code ArtifactRef}, also for an id that is not valid. */
  static JsonObject ref(String id, Digest digest) {
    return object("id", new JsonString(id), "digest", digest.toJson());
  }

  /** The violations with a pointer prefix, e.g. {@code /profile}. */
  static List<Violation> prefixed(String prefix, List<Violation> violations) {
    List<Violation> out = new ArrayList<>(violations.size());
    for (Violation v : violations) {
      out.add(new Violation(v.code(), prefix + v.pointer(), v.message()));
    }
    return out;
  }
}
