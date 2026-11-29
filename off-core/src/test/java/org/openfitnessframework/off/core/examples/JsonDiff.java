package org.openfitnessframework.off.core.examples;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeSet;
import org.openfitnessframework.off.core.canon.Jcs;
import org.openfitnessframework.off.core.json.JsonArray;
import org.openfitnessframework.off.core.json.JsonObject;
import org.openfitnessframework.off.core.json.JsonPointer;
import org.openfitnessframework.off.core.json.JsonValue;
import org.openfitnessframework.off.core.json.OffJson;

/** Finds the first JSON Pointer at which two JSON trees differ (PROJ-12 AC-14). */
final class JsonDiff {

  private JsonDiff() {}

  /**
   * Returns the first pointer (members in code-point order, array elements in order) at which the
   * trees differ, or empty if they are equal. Both trees are normalised through JCS first, so the
   * spelling of numbers cannot differ.
   */
  static Optional<String> firstDifference(JsonValue expected, JsonValue actual) {
    return walk("", normalise(expected), normalise(actual));
  }

  /** Writes a tree as JCS and reads it back. */
  static JsonValue normalise(JsonValue tree) {
    return OffJson.parse(Jcs.write(tree).value()).value();
  }

  private static Optional<String> walk(String pointer, JsonValue expected, JsonValue actual) {
    if (expected instanceof JsonObject e && actual instanceof JsonObject a) {
      Map<String, JsonValue> em = e.members();
      Map<String, JsonValue> am = a.members();
      TreeSet<String> names = new TreeSet<>(em.keySet());
      names.addAll(am.keySet());
      for (String name : names) {
        JsonValue ev = em.get(name);
        JsonValue av = am.get(name);
        String child = JsonPointer.append(pointer, name);
        if (ev == null || av == null) {
          return Optional.of(child);
        }
        Optional<String> found = walk(child, ev, av);
        if (found.isPresent()) {
          return found;
        }
      }
      return Optional.empty();
    }
    if (expected instanceof JsonArray e && actual instanceof JsonArray a) {
      List<JsonValue> el = e.elements();
      List<JsonValue> al = a.elements();
      for (int i = 0; i < Math.min(el.size(), al.size()); i++) {
        Optional<String> found = walk(JsonPointer.append(pointer, i), el.get(i), al.get(i));
        if (found.isPresent()) {
          return found;
        }
      }
      return el.size() == al.size()
          ? Optional.empty()
          : Optional.of(JsonPointer.append(pointer, Math.min(el.size(), al.size())));
    }
    return expected.equals(actual) ? Optional.empty() : Optional.of(pointer);
  }
}
